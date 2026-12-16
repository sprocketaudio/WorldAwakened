package net.sprocketgames.worldawakened.progression.trigger;

import java.util.Optional;
import java.util.Set;

import net.minecraft.resources.Identifier;

public record WorldAwakenedTriggerMatchContext(
        Identifier triggerType,
        Optional<Identifier> targetedRuleId,
        boolean hasPlayerContext,
        Identifier dimensionId,
        Optional<Identifier> advancementId,
        Optional<Identifier> entityId,
        Set<Identifier> entityTags,
        boolean bossFlagMapMatch,
        Optional<Identifier> manualTriggerId,
        long nowMillis,
        Set<Identifier> worldStageSnapshot,
        Set<Identifier> playerStageSnapshot,
        WorldAwakenedTriggerStateSnapshot worldTriggerStateSnapshot,
        WorldAwakenedTriggerStateSnapshot playerTriggerStateSnapshot,
        long worldDay,
        Optional<Identifier> targetId) {
}
