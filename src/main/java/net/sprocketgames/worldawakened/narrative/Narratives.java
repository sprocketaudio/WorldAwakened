package net.sprocketgames.worldawakened.narrative;

import static net.sprocketgames.worldawakened.WorldAwakenedMod.*;
import static net.sprocketgames.worldawakened.narrative.NarrativeInbox.State.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.network.*;
import net.sprocketgames.worldawakened.progression.*;
import net.sprocketgames.worldawakened.progression.event.WorldAwakenedStageUnlockedEvent;

/** Server-thread delivery. A session can acknowledge only its own current, published version. */
public final class Narratives {
    private Narratives() {}
    private record Session(Identifier id, long token, long generation) {}
    private static final Map<ServerPlayer,Session> sessions = new WeakHashMap<>();
    private static Map<Identifier,List<NarrativeDefinition>> stages = Map.of();
    private static long sequence;

    public static Map<Identifier,NarrativeDefinition> definitions() {
        return DATAPACK_SERVICE.currentSnapshot().data().narratives();
    }

    public static void compile() {
        Map<Identifier,List<NarrativeDefinition>> index = new HashMap<>();
        for (var value:definitions().values()) if (value.enabled() && value.stage()!=null)
            index.computeIfAbsent(value.stage(), ignored -> new ArrayList<>()).add(value);
        stages=Map.copyOf(index);
        sessions.clear();
    }

    public static void stageUnlocked(WorldAwakenedStageUnlockedEvent event) {
        for (var story:stages.getOrDefault(event.stageId(),List.of())) {
            if (event.player()!=null) deliver(event.player(),story.id());
            else if (story.audience().equals("server") || (story.audience().equals("progression_group")
                    && WorldAwakenedConfigService.settings().progressionMode()==WorldAwakenedProgressionMode.PER_SERVER)) grantKnown(event.level(),story.id());
        }
    }

    public static int deliver(ServerPlayer player, Identifier id) {
        var story=definitions().get(id);
        if (story==null || !story.enabled()) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot deliver narrative {}. Check the enabled definition and reload.",id);
            return 0;
        }
        var level=player.level();
        if (story.audience().equals("server")) return grantKnown(level,id);
        if (story.audience().equals("progression_group")) {
            switch (STAGE_SERVICE.progressionOwner(player).kind()) {
                case SERVER -> { return grantKnown(level,id); }
                case FTB_TEAM -> { return grantGroup(level,WorldAwakenedFtbTeamsIntegration.members(player),id); }
                default -> {}
            }
        }
        return grant(player,id) ? 1 : 0;
    }

    private static int grantKnown(ServerLevel level,Identifier id) {
        var ids=new HashSet<>(WorldAwakenedPlayerProgressionSavedData.get(level).playerStates().keySet());
        level.getServer().getPlayerList().getPlayers().forEach(p -> ids.add(p.getUUID()));
        return grantGroup(level,ids,id);
    }

    public static boolean received(ServerPlayer player,Identifier id) {
        return inbox(player).state(id)!=null;
    }

    public static boolean grant(ServerPlayer player,Identifier id) {
        return grantGroup(player.level(), List.of(player.getUUID()),id)>0;
    }

    /** Explicit script recipients, including offline UUIDs. No implicit membership expansion. */
    public static int grantGroup(ServerLevel level,Collection<UUID> recipients,Identifier id) {
        var story=definitions().get(id);
        if (story==null || !story.enabled() || !WorldAwakenedFeatureGates.modEnabled()) return 0;
        var data=WorldAwakenedPlayerProgressionSavedData.get(level);
        int count=0;
        for (UUID uuid:recipients) {
            if (uuid==null || !data.getOrCreate(uuid).narratives.grant(story)) continue;
            var player=level.getServer().getPlayerList().getPlayer(uuid);
            if (player!=null) PlayerJourney.changed(player);
            count++;
        }
        return count;
    }

    public static boolean reading(ServerPlayer player) {
        return sessions.containsKey(player);
    }

    public static boolean finished(ServerPlayer player, Identifier story) {
        return inbox(player).state(story) == COMPLETED;
    }

    private static NarrativeInbox inbox(ServerPlayer player) { // Server-owned story state
        return WorldAwakenedPlayerProgressionSavedData.get(player.level()).getOrCreate(player.getUUID()).narratives;
    }

    public static List<NarrativeEntry> archive(ServerPlayer player) {
        var box=inbox(player);
        return box.available(definitions()).stream().limit(512)
                .map(n->new NarrativeEntry(n.id().toString(),n.name(),box.state(n.id()).name(),n.replay())).toList();
    }

    public static JournalStatus status(ServerPlayer player, String theme, int unread, int pending) {
        if (!WorldAwakenedFeatureGates.modEnabled()) return new JournalStatus(theme,0,0,false,0,"",0);
        return status(inbox(player),definitions(),theme,unread,pending);
    }

    static JournalStatus status(NarrativeInbox box, Map<Identifier,NarrativeDefinition> definitions,
            String theme, int unread, int pending) {
        int stories=0;
        NarrativeDefinition next=null;
        for (var n:box.available(definitions)) {
            var state = box.state(n.id());
            if (state==COMPLETED) break;
            stories++;
            if (next==null && canAutoPlay(n,state,pending>0)) next=n;
        }
        return new JournalStatus(theme,unread,pending,false,stories,next==null?"":next.id().toString(),next==null?0:next.delay());
    }

    static boolean canAutoPlay(NarrativeDefinition story, NarrativeInbox.State state, boolean ascensionPending) {
        return story.enabled() && story.automatic() && state==PENDING
                && (!ascensionPending || story.allowWhileAscensionPending());
    }

    static boolean safeFromCombat(ServerPlayer player) {
        int hurtBy = player.getLastHurtByMobTimestamp();
        int hurtOther = player.getLastHurtMobTimestamp();
        return (hurtBy<=0 || player.tickCount-hurtBy>=100)
                && (hurtOther<=0 || player.tickCount-hurtOther>=100);
    }

    public static boolean preview(ServerPlayer player,Identifier id) {
        var n=definitions().get(id);
        return n!=null && send(player,n,"preview",0);
    }

    private static boolean send(ServerPlayer player,NarrativeDefinition n,String mode,long token) {
        var packet=new NarrativePayload(n.json(),WorldAwakenedConfigService.settings().ascensionTheme(),mode,token,0);
        if (player.connection==null || !player.connection.hasChannel(packet)) return false;
        PacketDistributor.sendToPlayer(player,packet);
        return true;
    }

    public static void request(ServerPlayer player,NarrativeRequest request) {
        if (!WorldAwakenedFeatureGates.modEnabled()) return;
        if (request.operation().equals("recap") || request.operation().equals("field") || request.operation().equals("field_read") || request.operation().equals("chapter_read")) {
            FieldNotes.request(player,request);
            return;
        }
        Identifier id=Identifier.tryParse(request.id());
        if (id==null) return;
        var story=definitions().get(id);
        if (story==null || !story.enabled()) return;
        var box=inbox(player);
        var state=box.state(id);
        if (state==null) return;
        long generation=DATAPACK_SERVICE.currentSnapshot().generation();
        switch (request.operation()) {
            case "manual","auto" -> {
                if (request.operation().equals("auto")) {
                    if (!safeFromCombat(player)) return;
                    boolean ascensionPending = WorldAwakenedFeatureGates.ascensionEnabled()
                            && !ASCENSION_SERVICE.pendingOffers(player.level(),player).isEmpty();
                    if (!canAutoPlay(story,state,ascensionPending)) return;
                }
                if (state==COMPLETED) {
                    if (story.archive() && story.replay()) send(player,story,"replay",0);
                    return;
                }
                var session=new Session(id,++sequence,generation);
                if (send(player,story,request.operation(),session.token())) sessions.put(player,session);
            }
            case "view","complete" -> {
                var session=sessions.get(player);
                if (session==null || session.token()!=request.token() || !session.id().equals(id)
                        || session.generation()!=generation) return;
                boolean complete=request.operation().equals("complete");
                if (box.advance(id,complete)) PlayerJourney.changed(player);
                if (complete) sessions.remove(player);
            }
            default -> {}
        }
    }
}
