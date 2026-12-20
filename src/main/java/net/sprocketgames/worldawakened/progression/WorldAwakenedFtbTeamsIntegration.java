package net.sprocketgames.worldawakened.progression;

import java.lang.reflect.Method;
import java.util.Optional;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;

/** Optional, reflection-only FTB Teams bridge. A missing or changed API simply means solo progress. */
public final class WorldAwakenedFtbTeamsIntegration {
    private WorldAwakenedFtbTeamsIntegration() {}

    private static final java.util.concurrent.atomic.AtomicBoolean warned = new java.util.concurrent.atomic.AtomicBoolean();

    private record Binding(Method api, Method manager, Method lookup, Method personal, Method id) {
        static Binding bind() {
            try {
                Class<?> api = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
                Method entry = api.getMethod("api");
                Method manager = entry.getReturnType().getMethod("getManager");
                Class<?> team = Class.forName("dev.ftb.mods.ftbteams.api.Team");
                return new Binding(entry, manager, manager.getReturnType().getMethod("getTeamForPlayer", ServerPlayer.class),
                        team.getMethod("isPlayerTeam"), team.getMethod("getId"));
            } catch (ReflectiveOperationException | LinkageError ex) {
                warn(ex);
                return null;
            }
        }
    }

    private static final class Api {
        static final Binding BINDING = Binding.bind();
    }

    public static Optional<String> teamId(ServerPlayer player) {
        if (player == null || !ModList.get().isLoaded("ftbteams")) return Optional.empty();
        Binding binding = Api.BINDING;
        if (binding == null) return Optional.empty();
        try {
            // Cache the interface methods only. Membership and the manager can change without a reload.
            Object manager = binding.manager.invoke(binding.api.invoke(null));
            if (manager == null) return Optional.empty();
            Optional<?> result = (Optional<?>) binding.lookup.invoke(manager, player);
            if (result.isEmpty() || (boolean) binding.personal.invoke(result.get())) return Optional.empty();
            return Optional.ofNullable(binding.id.invoke(result.get())).map(Object::toString).filter(id -> !id.isBlank());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            warn(ex);
            return Optional.empty();
        }
    }

    public static java.util.Set<java.util.UUID> members(ServerPlayer player) {
        if (teamId(player).isEmpty()) return java.util.Set.of(player.getUUID());
        try {
            Binding b = Api.BINDING;
            Object manager = b.manager.invoke(b.api.invoke(null));
            var team = (Optional<?>) b.lookup.invoke(manager,player);
            var ids = new java.util.HashSet<java.util.UUID>();
            ids.add(player.getUUID());
            if (team.isPresent()) {
                var method = Class.forName("dev.ftb.mods.ftbteams.api.Team").getMethod("getMembers");
                for (Object id : (java.util.Set<?>)method.invoke(team.get())) if (id instanceof java.util.UUID uuid) ids.add(uuid);
            }
            return java.util.Set.copyOf(ids);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            warn(ex);
            return java.util.Set.of(player.getUUID());
        }
    }

    public static void watchMembership(java.util.function.Consumer<ServerPlayer> reconcile) {
        if (!ModList.get().isLoaded("ftbteams")) return;
        try {
            var type = Class.forName("dev.ftb.mods.ftbteams.api.neoforge.FTBTeamsEvent$PlayerChangedTeam")
                    .asSubclass(net.neoforged.bus.api.Event.class);
            var data = type.getMethod("getEventData");
            var player = Class.forName("dev.ftb.mods.ftbteams.api.event.PlayerChangedTeamEvent$Data").getMethod("player");
            // FTB may still be updating its membership maps during the callback. Resolve the final
            // owner once per changed member before the journal publishes this tick's updates.
            var pending = new java.util.LinkedHashSet<java.util.UUID>();
            var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            bus.addListener(type, event -> {
                try {
                    if (player.invoke(data.invoke(event)) instanceof ServerPlayer member
                            && WorldAwakenedConfigService.settings().progressionMode() == WorldAwakenedProgressionMode.PER_PLAYER) {
                        // Mark the old view stale before any new-owner unlock can send a banner.
                        PlayerJourney.invalidate(member);
                        pending.add(member.getUUID());
                    }
                } catch (ReflectiveOperationException ex) {
                    warn(ex);
                }
            });
            bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post tick) -> {
                if (pending.isEmpty()) return;
                var batch = java.util.List.copyOf(pending);
                pending.clear();
                for (var id : batch) {
                    var member = tick.getServer().getPlayerList().getPlayer(id);
                    if (member != null) reconcile.accept(member);
                }
            });
            bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> pending.clear());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("FTB Teams change events unavailable. Journal membership refreshes on login or next progress update.", ex);
        }
    }

    private static void warn(Throwable error) {
        if (warned.compareAndSet(false, true)) {
            com.mojang.logging.LogUtils.getLogger().warn("FTB Teams lookup failed. Using solo progression. Check the installed FTB Teams API.", error);
        }
    }
}
