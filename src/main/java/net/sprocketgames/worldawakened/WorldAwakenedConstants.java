package net.sprocketgames.worldawakened;

import net.minecraft.resources.Identifier;

public final class WorldAwakenedConstants {
    public static final String MOD_ID = "worldawakened";
    public static final String MOD_NAME = "World Awakened";

    private WorldAwakenedConstants() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}

