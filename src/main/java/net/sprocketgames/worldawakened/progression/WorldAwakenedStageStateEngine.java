package net.sprocketgames.worldawakened.progression;

import java.util.Comparator;
import java.util.Optional;

import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.data.definition.StageUnlockPolicy;

public final class WorldAwakenedStageStateEngine {
    private static final Comparator<StageDefinition> GROUP_HIGHEST_ORDER = Comparator
            .comparingInt(StageDefinition::sortIndex)
            .thenComparing(stage -> stage.id().toString());

    private WorldAwakenedStageStateEngine() {
    }

    public static int unlockDefaultStages(
            WorldAwakenedStageRegistry registry,
            WorldAwakenedMutableStageState stageState,
            long unlockTimestampMillis) {
        int unlocked = 0;
        for (StageDefinition definition : registry.defaultStages()) {
            WorldAwakenedStageMutationResult result = unlockStage(
                    registry,
                    stageState,
                    definition.id(),
                    "default_unlocked",
                    unlockTimestampMillis);
            if (result.status() == WorldAwakenedStageMutationStatus.UNLOCKED) {
                unlocked++;
            }
        }
        return unlocked;
    }

    public static WorldAwakenedStageMutationResult unlockStage(
            WorldAwakenedStageRegistry registry,
            WorldAwakenedMutableStageState stageState,
            Identifier requestedStageId,
            String source,
            long unlockTimestampMillis) {
        Optional<Identifier> resolvedOpt = registry.resolveCanonicalId(requestedStageId);
        if (resolvedOpt.isEmpty()) {
            return WorldAwakenedStageMutationResult.invalid(requestedStageId, "Unknown stage id or alias: " + requestedStageId);
        }

        Identifier resolvedStageId = resolvedOpt.get();
        if (stageState.unlockedStages().contains(resolvedStageId)) {
            return WorldAwakenedStageMutationResult.alreadyUnlocked(
                    requestedStageId,
                    resolvedStageId,
                    "Stage already unlocked: " + resolvedStageId);
        }

        StageDefinition definition = registry.definition(resolvedStageId).orElse(null);
        if (definition == null) {
            return WorldAwakenedStageMutationResult.invalid(requestedStageId, "Resolved stage is missing from registry: " + resolvedStageId);
        }

        Optional<Identifier> replacedStageId = Optional.empty();
        if (definition.progressionGroup().isPresent()) {
            String groupId = definition.progressionGroup().get();
            Identifier activeStage = stageState.activeGroupStages().get(groupId);
            if (activeStage != null && !activeStage.equals(resolvedStageId) && stageState.unlockedStages().contains(activeStage)) {
                if (definition.unlockPolicy() == StageUnlockPolicy.EXCLUSIVE_GROUP) {
                    return WorldAwakenedStageMutationResult.blocked(
                            requestedStageId,
                            Optional.of(resolvedStageId),
                            "Group '" + groupId + "' already has active stage " + activeStage + " and policy is exclusive_group");
                }
                if (definition.unlockPolicy() == StageUnlockPolicy.REPLACE_GROUP) {
                    replacedStageId = Optional.of(activeStage);
                    clearStage(stageState, activeStage);
                }
            }
            stageState.activeGroupStages().put(groupId, resolvedStageId);
        }

        stageState.unlockedStages().add(resolvedStageId);
        stageState.unlockTimestamps().put(resolvedStageId, unlockTimestampMillis);
        stageState.unlockSources().put(resolvedStageId, source);
        stageState.markDirty();

        return WorldAwakenedStageMutationResult.unlocked(
                requestedStageId,
                resolvedStageId,
                replacedStageId,
                "Unlocked stage " + resolvedStageId);
    }

    public static WorldAwakenedStageMutationResult lockStage(
            WorldAwakenedStageRegistry registry,
            WorldAwakenedMutableStageState stageState,
            Identifier requestedStageId,
            boolean allowRegression) {
        Optional<Identifier> resolvedOpt = registry.resolveCanonicalId(requestedStageId);
        Identifier targetStageId = resolvedOpt.orElse(requestedStageId);
        boolean isKnownInactive = resolvedOpt.isEmpty() && stageState.unlockedStages().contains(requestedStageId);

        if (!stageState.unlockedStages().contains(targetStageId)) {
            if (isKnownInactive) {
                targetStageId = requestedStageId;
            } else if (resolvedOpt.isPresent()) {
                return WorldAwakenedStageMutationResult.alreadyLocked(
                        requestedStageId,
                        resolvedOpt.get(),
                        "Stage already locked: " + resolvedOpt.get());
            } else {
                return WorldAwakenedStageMutationResult.invalid(requestedStageId, "Unknown stage id or alias: " + requestedStageId);
            }
        }

        if (!allowRegression) {
            return WorldAwakenedStageMutationResult.blocked(
                    requestedStageId,
                    Optional.of(targetStageId),
                    "Stage regression is disabled by config");
        }

        clearStage(stageState, targetStageId);
        stageState.markDirty();
        return WorldAwakenedStageMutationResult.locked(
                requestedStageId,
                targetStageId,
                "Locked stage " + targetStageId);
    }

    public static boolean isStageUnlocked(
            WorldAwakenedStageRegistry registry,
            WorldAwakenedMutableStageState stageState,
            Identifier requestedStageId) {
        Optional<Identifier> resolvedOpt = registry.resolveCanonicalId(requestedStageId);
        if (resolvedOpt.isPresent()) {
            return stageState.unlockedStages().contains(resolvedOpt.get());
        }
        return stageState.unlockedStages().contains(requestedStageId);
    }

    public static Optional<Identifier> getHighestUnlockedStageInGroup(
            WorldAwakenedStageRegistry registry,
            WorldAwakenedMutableStageState stageState,
            String groupId) {
        if (groupId == null || groupId.isBlank()) {
            return Optional.empty();
        }

        Identifier activeStage = stageState.activeGroupStages().get(groupId);
        if (activeStage != null && stageState.unlockedStages().contains(activeStage)) {
            return Optional.of(activeStage);
        }

        return registry.stagesInGroup(groupId).stream()
                .filter(stage -> stageState.unlockedStages().contains(stage.id()))
                .max(GROUP_HIGHEST_ORDER)
                .map(StageDefinition::id);
    }

    private static void clearStage(WorldAwakenedMutableStageState stageState, Identifier stageId) {
        stageState.unlockedStages().remove(stageId);
        stageState.unlockTimestamps().remove(stageId);
        stageState.unlockSources().remove(stageId);
        stageState.activeGroupStages().entrySet().removeIf(entry -> stageId.equals(entry.getValue()));
    }
}

