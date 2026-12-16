package net.sprocketgames.worldawakened.progression;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.progression.event.WorldAwakenedStageUnlockedEvent;

public final class WorldAwakenedStageService {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final WorldAwakenedDatapackService datapackService;
    private final AtomicReference<CachedStageRegistry> registryCache = new AtomicReference<>(
            new CachedStageRegistry(Instant.EPOCH, WorldAwakenedStageRegistry.empty()));

    public WorldAwakenedStageService(WorldAwakenedDatapackService datapackService) {
        this.datapackService = datapackService;
    }

    public WorldAwakenedStageRegistry stageRegistry() {
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        CachedStageRegistry cached = registryCache.get();
        if (cached.loadedAt().equals(snapshot.loadedAt())) {
            return cached.registry();
        }

        WorldAwakenedStageRegistry rebuilt = WorldAwakenedStageRegistry.from(snapshot.data().stages());
        registryCache.set(new CachedStageRegistry(snapshot.loadedAt(), rebuilt));
        return rebuilt;
    }

    public boolean isStageUnlocked(ServerLevel level, Identifier stageId) {
        return isStageUnlocked(level, null, stageId);
    }

    public boolean isStageUnlocked(ServerLevel level, ServerPlayer player, Identifier stageId) {
        SelectedStageState selectedState = selectStageState(level, player);
        return WorldAwakenedStageStateEngine.isStageUnlocked(stageRegistry(), selectedState.stageState(), stageId);
    }

    public WorldAwakenedStageMutationResult unlockStage(ServerLevel level, Identifier stageId, String source) {
        return unlockStage(level, null, stageId, source);
    }

    public WorldAwakenedStageMutationResult unlockStage(ServerLevel level, ServerPlayer player, Identifier stageId, String source) {
        SelectedStageState selectedState = selectStageState(level, player);
        String normalizedSource = source == null ? "unknown" : source;
        WorldAwakenedStageMutationResult result = WorldAwakenedStageStateEngine.unlockStage(
                stageRegistry(),
                selectedState.stageState(),
                stageId,
                normalizedSource,
                System.currentTimeMillis());

        if (result.status() == WorldAwakenedStageMutationStatus.UNLOCKED && result.resolvedStageId().isPresent()) {
            if (result.replacedStageId().isPresent()) PlayerJourney.reset(level, player);
            NeoForge.EVENT_BUS.post(new WorldAwakenedStageUnlockedEvent(
                    level,
                    player,
                    result.resolvedStageId().get(),
                    normalizedSource,
                    selectedState.configuredMode(),
                    selectedState.effectiveMode(),
                    selectedState.usedWorldFallback()));
        }

        return result;
    }

    public WorldAwakenedStageMutationResult lockStage(ServerLevel level, Identifier stageId) {
        return lockStage(level, null, stageId);
    }

    public WorldAwakenedStageMutationResult lockStage(ServerLevel level, ServerPlayer player, Identifier stageId) {
        SelectedStageState selectedState = selectStageState(level, player);
        var result = WorldAwakenedStageStateEngine.lockStage(
                stageRegistry(),
                selectedState.stageState(),
                stageId,
                true);
        if (result.status() == WorldAwakenedStageMutationStatus.LOCKED) PlayerJourney.reset(level, player);
        return result;
    }

    public Set<Identifier> getUnlockedStages(ServerLevel level) {
        return getUnlockedStages(level, null);
    }

    public Set<Identifier> getUnlockedStages(ServerLevel level, ServerPlayer player) {
        SelectedStageState selectedState = selectStageState(level, player);
        return Set.copyOf(selectedState.stageState().unlockedStages());
    }

    /** The phase/trigger/rule state for this player in the configured ownership mode. */
    public WorldAwakenedProgressionState progressionState(ServerLevel level, ServerPlayer player) {
        return selectStageState(level, player).state();
    }

    public WorldAwakenedProgressionOwner progressionOwner(ServerPlayer player) {
        WorldAwakenedProgressionMode mode = configuredMode();
        return WorldAwakenedProgressionOwner.resolve(mode, player == null ? null : player.getUUID(),
                mode == WorldAwakenedProgressionMode.PER_PLAYER
                        ? WorldAwakenedFtbTeamsIntegration.teamId(player) : java.util.Optional.empty());
    }

    /** Returns the current effective phase for each progression group. */
    public Set<Identifier> getActiveStages(ServerLevel level, ServerPlayer player) {
        SelectedStageState selectedState = selectStageState(level, player);
        return stageRegistry().activeStageIds(
                selectedState.stageState().unlockedStages(),
                selectedState.stageState().activeGroupStages());
    }

    public Set<Identifier> getActiveStages(ServerLevel level) {
        return getActiveStages(level, null);
    }

    public Optional<Identifier> getHighestStageInGroup(ServerLevel level, String groupId) {
        return getHighestStageInGroup(level, null, groupId);
    }

    public Optional<Identifier> getHighestStageInGroup(ServerLevel level, ServerPlayer player, String groupId) {
        SelectedStageState selectedState = selectStageState(level, player);
        return WorldAwakenedStageStateEngine.getHighestUnlockedStageInGroup(
                stageRegistry(),
                selectedState.stageState(),
                groupId);
    }

    public WorldAwakenedEffectiveStageContext getEffectiveStageContext(ServerLevel level, ServerPlayer player, Entity entity) {
        SelectedStageState selectedState = selectStageState(level, player);
        WorldAwakenedStageRegistry registry = stageRegistry();
        Set<Identifier> unlockedStages = Set.copyOf(selectedState.stageState().unlockedStages());
        Set<Identifier> activeStages = registry.activeStageIds(
                unlockedStages,
                selectedState.stageState().activeGroupStages());
        Set<Identifier> inactiveStages = registry.inactiveStageIds(unlockedStages);

        return new WorldAwakenedEffectiveStageContext(
                selectedState.configuredMode(),
                selectedState.effectiveMode(),
                selectedState.usedWorldFallback(),
                unlockedStages,
                activeStages,
                inactiveStages,
                selectedState.stageState().activeGroupStages());
    }

    WorldAwakenedMutableStageState journalState(ServerPlayer player) {
        return selectStageState(player.level(), player).stageState();
    }

    private SelectedStageState selectStageState(ServerLevel level, ServerPlayer player) {
        WorldAwakenedProgressionMode configuredMode = configuredMode();

        if (configuredMode == WorldAwakenedProgressionMode.PER_PLAYER && player != null) {
            WorldAwakenedProgressionOwner owner = progressionOwner(player);
            WorldAwakenedProgressionState state = switch (owner.kind()) {
                case FTB_TEAM -> WorldAwakenedTeamProgressionSavedData.get(level).getOrCreate(owner.key());
                case PLAYER -> WorldAwakenedPlayerProgressionSavedData.get(level).getOrCreate(player.getUUID());
                case SERVER -> WorldAwakenedWorldProgressionSavedData.get(level);
            };
            return withDefaultStages(new SelectedStageState(
                    state,
                    configuredMode,
                    WorldAwakenedProgressionMode.PER_PLAYER,
                    false));
        }

        WorldAwakenedWorldProgressionSavedData worldData = WorldAwakenedWorldProgressionSavedData.get(level);
        boolean useFallback = configuredMode != WorldAwakenedProgressionMode.PER_SERVER;
        return withDefaultStages(new SelectedStageState(
                worldData,
                configuredMode,
                WorldAwakenedProgressionMode.PER_SERVER,
                useFallback));
    }

    private static WorldAwakenedProgressionMode configuredMode() {
        return WorldAwakenedConfigService.settings().progressionMode();
    }

    private SelectedStageState withDefaultStages(SelectedStageState selectedState) {
        WorldAwakenedStageStateEngine.unlockDefaultStages(
                stageRegistry(),
                selectedState.stageState(),
                System.currentTimeMillis());
        return selectedState;
    }

    private record CachedStageRegistry(Instant loadedAt, WorldAwakenedStageRegistry registry) {
    }

    private record SelectedStageState(
            WorldAwakenedProgressionState state,
            WorldAwakenedProgressionMode configuredMode,
            WorldAwakenedProgressionMode effectiveMode,
            boolean usedWorldFallback) {
        WorldAwakenedMutableStageState stageState() { return state; }
    }
}

