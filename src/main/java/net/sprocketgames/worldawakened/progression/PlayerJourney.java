package net.sprocketgames.worldawakened.progression;

import static net.sprocketgames.worldawakened.WorldAwakenedMod.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import net.sprocketgames.worldawakened.narrative.Narratives;
import net.minecraft.server.level.ServerLevel;
import net.sprocketgames.worldawakened.network.JournalStatus;
import java.util.WeakHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sprocketgames.worldawakened.ascension.AscensionPresentation;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionRewardEffects;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedCommonConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.network.JourneyPayload;
import net.sprocketgames.worldawakened.network.ProgressHudPayload;
import net.sprocketgames.worldawakened.progression.event.WorldAwakenedStageUnlockedEvent;

/** Only server projections are sent to clients. Never send another player's progress or locked content. */
public final class PlayerJourney {
    private record Seen(long instance, boolean warning, Component name, long refreshAt) {}
    private final Map<ServerPlayer, Seen> seen = new WeakHashMap<>();

    public static void encounterHud(ServerPlayer player,String state,String title,String detail,long warning,long end,
            long duration,String icon,float progress) {
        send(player,new ProgressHudPayload(theme(),state,"",Component.literal(title),Component.literal(detail),
                warning,end,duration,icon,progress));
    }

    private static String theme() { // Selected resource pack theme
        return WorldAwakenedConfigService.settings().ascensionTheme();
    }

    private static Component name(StageDefinition phase) {
        return AscensionPresentation.component(phase.displayName(), phase.id().getPath().replace('_', ' '));
    }

    private static Component description(StageDefinition phase) {
        return phase.description().map(value -> AscensionPresentation.component(value, "")).orElseGet(Component::empty);
    }

    private static boolean send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection == null || !player.connection.hasChannel(payload)) return false;
        PacketDistributor.sendToPlayer(player, payload);
        return true;
    }

    private record View(long token, String owner, Map<Identifier, Long> shown, ChapterView chapter) {}
    record ChapterView(Identifier phase, long unlocked, JournalDefinition recap, int index) {
        boolean matches(Map<Identifier, Long> visible, JournalDefinition selected) {
            return recap == selected && Long.valueOf(unlocked).equals(visible.get(phase));
        }
    }
    private record Snapshot(String owner, Map<Identifier, Long> visible, Map<Identifier, Long> unread) {}
    private static final Map<ServerPlayer, View> views = new WeakHashMap<>();
    private static final Map<ServerPlayer, Boolean> dirty = new WeakHashMap<>();
    private static final Map<ServerPlayer, JournalStatus> sent = new WeakHashMap<>();
    private static long sequence;

    private static WorldAwakenedPlayerProgressionSavedData.PlayerStageState personal(ServerPlayer player) {
        return WorldAwakenedPlayerProgressionSavedData.get(player.level()).getOrCreate(player.getUUID());
    }

    static boolean visible(StageDefinition phase) {
        return phase != null && phase.enabled() && phase.visibleToPlayers();
    }

    private static Snapshot snapshot(ServerPlayer player) {
        var owner = STAGE_SERVICE.progressionOwner(player).key();
        var phases = STAGE_SERVICE.journalState(player);
        var registry = STAGE_SERVICE.stageRegistry();
        var visible = new HashMap<Identifier, Long>();
        for (var id : phases.unlockedStages()) {
            var phase = registry.definition(id).orElse(null);
            if (visible(phase))
                visible.put(id, phases.unlockTimestamps().getOrDefault(id, 0L));
        }
        var state = personal(player);
        var unread = state.journal.unread(owner, visible, state::markDirty);
        unread.keySet().removeIf(id -> "default_unlocked".equals(phases.unlockSources().get(id)));
        return new Snapshot(owner, visible, unread);
    }

    public static void changed(ServerPlayer player) {
        dirty.putIfAbsent(player, false);
    }

    /** Refresh journal data without cancelling earned banners waiting behind an open screen. */
    public static void refresh(ServerPlayer player) {
        views.remove(player);
        changed(player);
    }

    public static void invalidate(ServerPlayer player) {
        views.remove(player);
        dirty.put(player, true);
    }

    public static void reset(ServerLevel level, ServerPlayer target) {
        var owner = STAGE_SERVICE.progressionOwner(target);
        for (var player : level.getServer().getPlayerList().getPlayers())
            if (owner.equals(STAGE_SERVICE.progressionOwner(player))) invalidate(player);
    }

    private static int pending(ServerPlayer player) {
        return WorldAwakenedFeatureGates.ascensionEnabled() ? personal(player).pendingAscensionOfferInstances().size() : 0;
    }

    private static void publish(ServerPlayer player, boolean clear) {
        boolean enabled = WorldAwakenedFeatureGates.modEnabled();
        int unread = enabled ? snapshot(player).unread().size() + Integer.bitCount(FieldNotes.unreadChapters(player)) : 0;
        var status = Narratives.status(player,theme(),unread,enabled ? pending(player) : 0);
        if (clear || !status.equals(sent.get(player))) {
            var packet = clear ? new JournalStatus(status.theme(), status.unread(), status.pending(), true,status.stories(),status.next(),status.delay()) : status;
            if (send(player, packet)) sent.put(player, status);
        }
    }

    public void unlocked(WorldAwakenedStageUnlockedEvent event) {
        if (!WorldAwakenedFeatureGates.modEnabled()) return;
        var phase = STAGE_SERVICE.stageRegistry().definition(event.stageId()).orElse(null);
        if (!visible(phase)) return;
        var owner = STAGE_SERVICE.progressionOwner(event.player());
        var packet = new ProgressHudPayload(theme(), "phase", WorldAwakenedConfigService.settings().journalTitle(),
                name(phase), description(phase), 0, 0, 0);
        for (ServerPlayer player : event.level().getServer().getPlayerList().getPlayers()) {
            if (!owner.equals(STAGE_SERVICE.progressionOwner(player))) continue;
            if (Boolean.TRUE.equals(dirty.remove(player))) publish(player, true);
            var state = personal(player);
            if (!state.journal.known(owner.key())) snapshot(player); // Establish a baseline even for an unlock during the login event.
            state.journal.unlocked(owner.key(), phase.id(), state::markDirty);
            changed(player);
            if (WorldAwakenedCommonConfig.ANNOUNCE_STAGE_UNLOCKS.get()) send(player, packet);
        }
    }

    public static void acknowledge(ServerPlayer player, long token) {
        var view = views.get(player);
        if (view == null || view.token() != token) return;
        views.remove(player);
        var now = snapshot(player);
        if (!now.owner().equals(view.owner())) return;
        var state = personal(player);
        state.journal.acknowledge(view.owner(), view.shown(), now.visible(), state::markDirty);
        var chapter = view.chapter();
        if (chapter != null && chapter.matches(now.visible(), FieldNotes.recap(player))
                && state.readChapters.add(chapter.recap().chapterKeys().get(chapter.index()))) {
            state.markDirty();
        }
        changed(player);
    }

    static StageDefinition latest(java.util.Collection<StageDefinition> phases, Map<Identifier,Long> times) {
        return phases.stream().filter(PlayerJourney::visible).filter(StageDefinition::journalCurrent)
                .max(Comparator.comparingLong((StageDefinition p)->times.getOrDefault(p.id(),0L))
                        .thenComparingInt(StageDefinition::sortIndex).thenComparing(p->p.id().toString()))
                .orElse(null);
    }

    public static int open(ServerPlayer player) {
        var data = snapshot(player);
        var registry = STAGE_SERVICE.stageRegistry();
        var active = STAGE_SERVICE.getActiveStages(player.level(),player);
        var phase = latest(active.stream().map(id->registry.definition(id).orElse(null)).toList(),data.visible());
        List<Component> current = phase==null ? List.of() : List.of(name(phase),description(phase));
        var recap = FieldNotes.recap(player);
        int unread = recap == null ? 0 : recap.unreadChapters(personal(player).readChapters);
        int index = phase == null || unread == 0 ? -1 : recap.displayedChapter(phase.id());
        ChapterView chapter = null;
        if (index >= 0 && (unread & (1 << index)) != 0 && data.visible().containsKey(phase.id())) {
            chapter = new ChapterView(phase.id(),data.visible().get(phase.id()),recap,index);
            // Show the button as it will look after the client confirms opening this view.
            unread &= ~(1 << index);
        }
        long token = data.unread().isEmpty() && chapter == null ? 0 : ++sequence;
        views.remove(player);
        if (token!=0) views.put(player,new View(token,data.owner(),Map.copyOf(data.unread()),chapter));
        changed(player);
        List<JourneyPayload.Claim> claims = WorldAwakenedFeatureGates.ascensionEnabled()
                ? ASCENSION_SERVICE.claimedLabels(player).entrySet().stream()
                    .map(e -> new JourneyPayload.Claim(e.getKey(),e.getValue())).toList() : List.of();
        return send(player, new JourneyPayload(theme(), WorldAwakenedConfigService.settings().journalTitle(),
                pending(player), token, current, claims, bonuses(player),
                new JourneyPayload.Sections(Narratives.archive(player),recap!=null,
                        unread!=0,
                        phase!=null && data.unread().containsKey(phase.id()),
                        FieldNotes.configured(),FieldNotes.list(player)))) ? 1 : 0;
    }

    private static List<JourneyPayload.Bonus> bonuses(ServerPlayer player) {
        List<JourneyPayload.Bonus> result = new ArrayList<>();
        if (!WorldAwakenedFeatureGates.ascensionEnabled()) return result;
        result.addAll(WorldAwakenedAscensionRewardEffects.attributeBonuses(player));
        result.addAll(WorldAwakenedAscensionRewardEffects.passiveBonuses(player));
        return result.stream().limit(512).toList();
    }

    public void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            changed(player);
            sync(player, true);
        }
    }

    public void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            changed(player);
            sync(player, true);
        }
    }

    public void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            changed(player);
            sync(player, true);
        }
    }

    public void tick(ServerTickEvent.Post event) {
        if (!dirty.isEmpty()) {
            var batch = new HashMap<>(dirty);
            dirty.clear();
            batch.forEach((player, clear) -> {
                if (player.level().getServer() == event.getServer() && !player.isRemoved()) publish(player, clear);
            });
        }
        if (event.getServer().getTickCount() % 20 != 0) return;
        if (seen.isEmpty() && !WorldAwakenedWorldProgressionSavedData.get(event.getServer().overworld()).invasionActive()) return;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) sync(player, false);
    }

    private void sync(ServerPlayer player, boolean force) {
        var level = player.level();
        var data = WorldAwakenedWorldProgressionSavedData.get(level);
        var previous = seen.get(player);
        if (INVASION_SERVICE.usesEncounterHud(player)) {
            seen.remove(player);
            return;
        }
        var event = INVASION_SERVICE.playerContext(level, player);
        long now = System.currentTimeMillis();
        if (!event.invasionActive()) {
            seen.remove(player);
            if (previous != null && !data.invasionActive()) {
                send(player, new ProgressHudPayload(theme(), "end", "", previous.name(), Component.empty(), 0, 0, 0));
            } else if (previous != null || force) {
                send(player, new ProgressHudPayload(theme(), "clear", "", Component.empty(), Component.empty(), 0, 0, 0));
            }
            return;
        }
        if (!force && previous != null && previous.instance() == event.instanceId()
                && previous.warning() == event.warningActive() && previous.refreshAt() > now) return;
        Identifier id = event.profileId().orElseThrow();
        var definition = DATAPACK_SERVICE.currentSnapshot().data().invasionProfiles().get(id);
        if (definition == null) return;
        Component name = AscensionPresentation.component(definition.displayName(), event.displayName());
        String multiplier = BigDecimal.valueOf(data.activeInvasionPressureModifier()).stripTrailingZeros().toPlainString();
        Component detail = Component.translatableWithFallback("invasion." + id.getNamespace() + "."
                + id.getPath().replace('/', '.') + ".description", "%s",
                Component.translatable("worldawakened.hud.pressure", multiplier));
        long warning = Math.max(0, data.activeInvasionWarningUntilMillis() - now);
        int duration = warning > 0 ? data.activeInvasionWarningSeconds() : data.activeInvasionDurationSeconds();
        if (send(player, new ProgressHudPayload(theme(), "pressure", "", name, detail,
                warning, Math.max(0, data.activeInvasionEndsAtMillis() - now), duration * 1000L))) {
            seen.put(player, new Seen(event.instanceId(), event.warningActive(), name, now + 30000));
        }
    }
}
