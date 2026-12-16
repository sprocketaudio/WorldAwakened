package net.sprocketgames.worldawakened.progression;

import java.util.Map;
import java.util.Set;

import net.minecraft.resources.Identifier;

public interface WorldAwakenedMutableStageState {
    Set<Identifier> unlockedStages();

    Map<Identifier, Long> unlockTimestamps();

    Map<Identifier, String> unlockSources();

    Map<String, Identifier> activeGroupStages();

    void markDirty();
}

