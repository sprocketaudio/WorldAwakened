package net.sprocketgames.worldawakened.progression;

import static net.sprocketgames.worldawakened.WorldAwakenedMod.*;
import static net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.network.*;

public final class FieldNotes {
    private FieldNotes() {}
    private static List<JournalDefinition> recaps=List.of();
    private static Map<Identifier,JournalDefinition> beasts=Map.of();
    private record Receipt(Identifier id,long token,long generation) {}
    private static final Map<ServerPlayer,Receipt> opened=new WeakHashMap<>();
    private static final Map<ServerPlayer,Receipt> reading = new WeakHashMap<>();
    private static long serial;

    public static void compile() {
        var data=DATAPACK_SERVICE.currentSnapshot().data();
        var catalog=new HashMap<Identifier,JournalDefinition>();
        var summaries=new ArrayList<JournalDefinition>();
        Set<Identifier> stories = new HashSet<>(), rewards = new HashSet<>();
        data.narratives().forEach((id, n) -> { if (n.enabled()) stories.add(id); });
        data.ascensionRewards().forEach((id, r) -> { if (r.enabled()) rewards.add(id); });
        for (var entry:data.journalEntries().values()) {
            if (!entry.enabled()) continue;
            var missing = entry.missing(data.stages().keySet(), rewards, stories, data.mobMutators().keySet());
            if (missing.isPresent()) {
                com.mojang.logging.LogUtils.getLogger().warn("Journal entry {} omitted. Check missing or disabled reference {}.", entry.id(), missing.get());
                continue;
            }
            if (!entry.bestiary()) summaries.add(entry);
            else {
                var mutator=data.mobMutators().get(entry.id());
                if (mutator!=null && mutator.enabled()) catalog.put(entry.id(),entry);
                else com.mojang.logging.LogUtils.getLogger().warn("Bestiary entry {} omitted. Enable a mutator with the same ID.",entry.id());
            }
        }
        summaries.sort(JournalDefinition.ORDER);
        recaps=List.copyOf(summaries);
        beasts=Map.copyOf(catalog);
        opened.clear();
        reading.clear();
    }

    private static WorldAwakenedPlayerProgressionSavedData.PlayerStageState state(ServerPlayer player) {
        return WorldAwakenedPlayerProgressionSavedData.get(player.level()).getOrCreate(player.getUUID());
    }

    public static boolean flag(ServerPlayer player, Identifier id) {
        var state=state(player);
        if (!state.journalFlags.add(id)) return false;
        state.markDirty();
        PlayerJourney.changed(player);
        return true;
    }

    static JournalDefinition recap(ServerPlayer player) {
        if (recaps.isEmpty()) return null;
        var s=state(player);
        return JournalDefinition.select(recaps,new JournalDefinition.Knowledge(
                STAGE_SERVICE.getActiveStages(player.level(),player),STAGE_SERVICE.stageRegistry(),
                s.chosenAscensionRewards(),s.narratives,s.journalFlags));
    }

    static int unreadChapters(ServerPlayer player) {
        var entry = recap(player);
        return entry == null ? 0 : entry.unreadChapters(state(player).readChapters);
    }

    static boolean configured() {return !beasts.isEmpty();}

    static List<NarrativeEntry> list(ServerPlayer player) {
        if (beasts.isEmpty()) return List.of();
        var s=state(player);
        return s.discoveries.stream().filter(beasts::containsKey)
                .sorted(Comparator.comparing((Identifier id)->s.readDiscoveries.contains(id)).thenComparing(Identifier::toString))
                .limit(512).map(id->new NarrativeEntry(id.toString(),beasts.get(id).page().name(),
                        s.readDiscoveries.contains(id) ? "known":"new",true)).toList();
    }

    /** Positive post-mitigation combat damage only. Never use a nearby entity or a pet's owner. */
    public static void combat(LivingEntity target,DamageSource source) {
        if (beasts.isEmpty() || !attributed(source)) return;
        var attacker=source.getEntity();
        if (attacker instanceof ServerPlayer p && target instanceof Mob mob) encounter(p,mob);
        else if (target instanceof ServerPlayer p && attacker instanceof Mob mob) encounter(p,mob);
    }

    static boolean attributed(DamageSource source) {
        var attacker = source.getEntity();
        return attacker instanceof LivingEntity && (source.getDirectEntity() == attacker
                || (source.getDirectEntity() instanceof Projectile projectile && projectile.getOwner() == attacker));
    }

    private static void encounter(ServerPlayer player,Mob mob) {
        if (player.isSpectator() || mob.isInvisibleTo(player)) return;
        var tag=mob.getPersistentData();
        if (!tag.contains(WA_MUTATION_IDS) || !isPipelineProcessed(tag)) return;
        var s=state(player);
        if (record(tag,beasts.keySet(),s.discoveries)) s.markDirty();
    }

    static boolean record(CompoundTag tag,Set<Identifier> allowed,Set<Identifier> discovered) {
        if (!isPipelineProcessed(tag)) return false;
        boolean changed=false;
        // Only successful components carry a source in the resolved list. Never decode parameters on hit.
        for (var raw:tag.getListOrEmpty(WA_MUTATION_IDS)) {
            var id=Identifier.tryParse(raw.asString().orElse(""));
            if (id==null || discovered.contains(id) || !allowed.contains(id)) continue;
            for (var part:tag.getListOrEmpty(WA_MUTATION_RESOLVED_COMPONENTS)) {
                if (part instanceof CompoundTag component && id.toString().equals(component.getStringOr("source",""))
                        && !component.getStringOr("type","").isBlank()) {
                    changed|=discovered.add(id);
                    break;
                }
            }
        }
        return changed;
    }

    public static void request(ServerPlayer player,NarrativeRequest request) {
        if (!WorldAwakenedFeatureGates.modEnabled()) return;
        var state=state(player);
        if (request.operation().equals("chapter_read")) {
            var receipt = reading.get(player);
            if (receipt == null || receipt.token() != request.token()
                    || receipt.generation() != DATAPACK_SERVICE.currentSnapshot().generation()) return;
            int index;
            try { index = Integer.parseInt(request.id()) - 1; }
            catch (NumberFormatException ignored) { return; }
            var entry = recap(player);
            if (entry == null || !entry.id().equals(receipt.id()) || index < 0 || index >= entry.chapterKeys().size()) return;
            if (state.readChapters.add(entry.chapterKeys().get(index))) {
                state.markDirty();
                PlayerJourney.changed(player);
            }
            return;
        }
        boolean recap=request.operation().equals("recap");
        var id=Identifier.tryParse(request.id());
        if (!recap && (id==null || !state.discoveries.contains(id) || !beasts.containsKey(id))) return;
        long generation=DATAPACK_SERVICE.currentSnapshot().generation();
        if (request.operation().equals("field_read")) {
            var receipt=opened.get(player);
            if (receipt!=null && receipt.id().equals(id) && receipt.generation()==generation && receipt.token()==request.token()) {
                opened.remove(player);
                if (state.readDiscoveries.add(id)) state.markDirty();
            }
            return;
        }
        var entry=recap ? recap(player) : beasts.get(id);
        if (entry==null) return;
        long token=++serial;
        if (recap) reading.put(player,new Receipt(entry.id(),token,generation));
        else opened.put(player,new Receipt(id,token,generation));
        PacketDistributor.sendToPlayer(player,new NarrativePayload(entry.page().json(),
                WorldAwakenedConfigService.settings().ascensionTheme(),request.operation(),token,entry.unreadChapters(state.readChapters)));
    }

    public static String inspect(ServerPlayer player) {
        var s=state(player);
        return "Discovered "+s.discoveries+" | Read "+s.readDiscoveries+" | Flags "+s.journalFlags;
    }

    public static int reset(ServerPlayer player,boolean flags) {
        var s=state(player);
        int count=flags?s.journalFlags.size():s.discoveries.size();
        if (flags) s.journalFlags.clear();
        else {s.discoveries.clear();s.readDiscoveries.clear();opened.remove(player);}
        if (count>0) { s.markDirty(); PlayerJourney.changed(player); }
        return count;
    }
}
