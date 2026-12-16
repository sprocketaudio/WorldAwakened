package net.sprocketgames.worldawakened.progression;

import java.util.Map;
import java.util.Set;

import net.minecraft.resources.Identifier;

public record WorldAwakenedEffectiveStageContext(
        WorldAwakenedProgressionMode configuredMode,
        WorldAwakenedProgressionMode effectiveMode,
        boolean usedWorldFallback,
        Set<Identifier> unlockedStages,
        Set<Identifier> activeStages,
        Set<Identifier> inactiveUnlockedStages,
        Map<String, Identifier> activeGroupStages) {
    public WorldAwakenedEffectiveStageContext {
        unlockedStages = Set.copyOf(unlockedStages);
        activeStages = Set.copyOf(activeStages);
        inactiveUnlockedStages = Set.copyOf(inactiveUnlockedStages);
        activeGroupStages = Map.copyOf(activeGroupStages);
    }
}

