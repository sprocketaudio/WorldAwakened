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
import net.minecraft.world.entity.ai.attributes.Attributes;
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

    private static String theme() {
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

    private record View(long token, String owner, Map<Identifier, Long> shown) {}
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
        var status = Narratives.status(player,theme(), enabled ? snapshot(player).unread().size() : 0,
                enabled ? pending(player) : 0);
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
        changed(player);
    }

    public static int open(ServerPlayer player) {
        var data = snapshot(player);
        var active = STAGE_SERVICE.getActiveStages(player.level(), player);
        List<Component> current = new ArrayList<>(), history = new ArrayList<>();
        List<Integer> markers = new ArrayList<>();
        var shown = new HashMap<Identifier, Long>();
        // Stable within each group, with unread entries first even at the packet limit.
        var registry = STAGE_SERVICE.stageRegistry();
        var ordered = data.visible().keySet().stream().map(id -> registry.definition(id).orElseThrow())
                .sorted(Comparator.comparing((StageDefinition p) -> !data.unread().containsKey(p.id()))
                        .thenComparingInt(StageDefinition::sortIndex).thenComparing(p -> p.id().toString())).toList();
        for (var phase : ordered) {
            boolean selected = active.contains(phase.id());
            var list = selected ? current : history;
            if (list.size() >= 512) continue;
            if (data.unread().containsKey(phase.id())) {
                markers.add(selected ? list.size() : -1 - list.size());
                shown.put(phase.id(), data.unread().get(phase.id()));
            }
            list.add(name(phase));
            if (selected) list.add(description(phase));
        }
        long token = shown.isEmpty() ? 0 : ++sequence;
        views.remove(player);
        if (token != 0) views.put(player, new View(token, data.owner(), shown));
        changed(player);
        return send(player, new JourneyPayload(theme(), WorldAwakenedConfigService.settings().journalTitle(),
                pending(player), token, markers, current, history,
                WorldAwakenedFeatureGates.ascensionEnabled() ? bounded(ASCENSION_SERVICE.claimedNames(player)) : List.of(),
                bonuses(player), new JourneyPayload.Sections(Narratives.archive(player),FieldNotes.recap(player)!=null,
                        FieldNotes.configured(),FieldNotes.list(player)))) ? 1 : 0;
    }

    private static List<Component> bounded(List<Component> entries) {
        return List.copyOf(entries.subList(0, Math.min(512, entries.size())));
    }

    private static List<Component> bonuses(ServerPlayer player) {
        List<Component> result = new ArrayList<>();
        // Sum only the permanent modifiers actually applied, including rolled values and suppression.
        var attributes = WorldAwakenedAscensionRewardEffects.managedAttributes().stream()
                .sorted(Comparator.comparing(a -> a.value().getDescriptionId())).toList();
        for (var attribute : attributes) {
            var instance = player.getAttribute(attribute);
            if (instance == null) continue;
            BigDecimal total = BigDecimal.ZERO;
            for (var modifier : instance.getModifiers()) {
                if (WorldAwakenedAscensionRewardEffects.isWorldAwakenedOwnedModifier(modifier.id())) {
                    total = total.add(BigDecimal.valueOf(modifier.amount()));
                }
            }
            if (total.signum() == 0) continue;
            boolean percent = attribute.equals(Attributes.KNOCKBACK_RESISTANCE);
            if (percent) total = total.movePointRight(2);
            String value = (total.signum() > 0 ? "+" : "") + total.stripTrailingZeros().toPlainString() + (percent ? "%" : "");
            result.add(Component.literal(value + " ").append(Component.translatable(attribute.value().getDescriptionId())));
        }
        return result;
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
        if (send(player, new ProgressHudPayload(theme(), "pressure", "", name, detail,
                Math.max(0, data.activeInvasionWarningUntilMillis() - now), Math.max(0, data.activeInvasionEndsAtMillis() - now),
                data.activeInvasionDurationSeconds() * 1000L))) {
            seen.put(player, new Seen(event.instanceId(), event.warningActive(), name, now + 30000));
        }
    }
}
