package net.sprocketgames.worldawakened.progression.trigger;

import net.minecraft.resources.Identifier;

public final class WorldAwakenedTriggerTypes {
    public static final Identifier PLAYER_ENTER_DIMENSION = id("player_enter_dimension");
    public static final Identifier ADVANCEMENT_COMPLETED = id("advancement_completed");
    public static final Identifier ENTITY_KILLED = id("entity_killed");
    public static final Identifier BOSS_KILLED = id("boss_killed");
    public static final Identifier ITEM_CRAFTED = id("item_crafted");
    public static final Identifier BLOCK_PLACED = id("block_placed");
    public static final Identifier BLOCK_BROKEN = id("block_broken");
    public static final Identifier WORLD_DAY_MILESTONE = id("world_day_milestone");
    public static final Identifier MANUAL_DEBUG = id("manual_debug");

    private WorldAwakenedTriggerTypes() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("worldawakened", path);
    }
}
