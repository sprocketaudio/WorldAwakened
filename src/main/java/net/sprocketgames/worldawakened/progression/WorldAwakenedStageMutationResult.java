package net.sprocketgames.worldawakened.progression;

import java.util.Optional;

import net.minecraft.resources.Identifier;

public record WorldAwakenedStageMutationResult(
        WorldAwakenedStageMutationStatus status,
        Identifier requestedStageId,
        Optional<Identifier> resolvedStageId,
        Optional<Identifier> replacedStageId,
        String message) {
    public WorldAwakenedStageMutationResult {
        resolvedStageId = resolvedStageId == null ? Optional.empty() : resolvedStageId;
        replacedStageId = replacedStageId == null ? Optional.empty() : replacedStageId;
        message = message == null ? "" : message;
    }

    public static WorldAwakenedStageMutationResult unlocked(
            Identifier requestedStageId,
            Identifier resolvedStageId,
            Optional<Identifier> replacedStageId,
            String message) {
        return new WorldAwakenedStageMutationResult(
                WorldAwakenedStageMutationStatus.UNLOCKED,
                requestedStageId,
                Optional.of(resolvedStageId),
                replacedStageId,
                message);
    }

    public static WorldAwakenedStageMutationResult alreadyUnlocked(
            Identifier requestedStageId,
            Identifier resolvedStageId,
            String message) {
        return new WorldAwakenedStageMutationResult(
                WorldAwakenedStageMutationStatus.ALREADY_UNLOCKED,
                requestedStageId,
                Optional.of(resolvedStageId),
                Optional.empty(),
                message);
    }

    public static WorldAwakenedStageMutationResult locked(
            Identifier requestedStageId,
            Identifier resolvedStageId,
            String message) {
        return new WorldAwakenedStageMutationResult(
                WorldAwakenedStageMutationStatus.LOCKED,
                requestedStageId,
                Optional.of(resolvedStageId),
                Optional.empty(),
                message);
    }

    public static WorldAwakenedStageMutationResult alreadyLocked(
            Identifier requestedStageId,
            Identifier resolvedStageId,
            String message) {
        return new WorldAwakenedStageMutationResult(
                WorldAwakenedStageMutationStatus.ALREADY_LOCKED,
                requestedStageId,
                Optional.of(resolvedStageId),
                Optional.empty(),
                message);
    }

    public static WorldAwakenedStageMutationResult blocked(
            Identifier requestedStageId,
            Optional<Identifier> resolvedStageId,
            String message) {
        return new WorldAwakenedStageMutationResult(
                WorldAwakenedStageMutationStatus.BLOCKED,
                requestedStageId,
                resolvedStageId,
                Optional.empty(),
                message);
    }

    public static WorldAwakenedStageMutationResult invalid(
            Identifier requestedStageId,
            String message) {
        return new WorldAwakenedStageMutationResult(
                WorldAwakenedStageMutationStatus.INVALID,
                requestedStageId,
                Optional.empty(),
                Optional.empty(),
                message);
    }
}

