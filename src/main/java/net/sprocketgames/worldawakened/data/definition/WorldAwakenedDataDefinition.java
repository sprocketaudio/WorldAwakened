package net.sprocketgames.worldawakened.data.definition;

import net.minecraft.resources.Identifier;

public interface WorldAwakenedDataDefinition {
    int schemaVersion();

    Identifier id();

    boolean enabled();
}

