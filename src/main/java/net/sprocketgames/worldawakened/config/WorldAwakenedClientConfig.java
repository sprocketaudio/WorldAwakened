package net.sprocketgames.worldawakened.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class WorldAwakenedClientConfig {
    private WorldAwakenedClientConfig() {
    }

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue SHOW_AFFIX_NAMES;
    public static final ModConfigSpec.BooleanValue MUTATION_NAMEPLATES;
    public static final ModConfigSpec.DoubleValue MUTATION_NAMEPLATE_DISTANCE;
    public static final ModConfigSpec.BooleanValue SHOW_STAGE_TOASTS;
    public static final ModConfigSpec.BooleanValue SHOW_INVASION_WARNING_OVERLAY;
    public enum Position { LEFT_OF_HOTBAR, RIGHT_OF_HOTBAR, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, DISABLED }
    public static final ModConfigSpec.EnumValue<Position> JOURNAL_POSITION;
    public static final ModConfigSpec.IntValue JOURNAL_X, JOURNAL_Y, STAGE_SECONDS;
    public static final ModConfigSpec.BooleanValue JOURNAL_KEY, JOURNAL_UNREAD, JOURNAL_PENDING, JOURNAL_PULSE, JOURNAL_PROMPT;
    public enum Motion { FULL, REDUCED, OFF }
    public static final ModConfigSpec.EnumValue<Motion> ASCENSION_MOTION;
    public static final ModConfigSpec.BooleanValue ASCENSION_PARTICLES;
    public static final ModConfigSpec.BooleanValue ASCENSION_SOUNDS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("client");
        SHOW_AFFIX_NAMES = builder.comment("Targeted mutation information in Jade. Independent of overhead nameplates.")
                .translation("worldawakened.configuration.jade_mutation_details").define("show_affix_names", true);
        MUTATION_NAMEPLATES = builder.comment("WA mutation names overhead, within camera distance and clear line of sight. Independent of Jade and outlines.")
                .translation("worldawakened.configuration.mutation_nameplates").define("mutation_nameplates", true);
        MUTATION_NAMEPLATE_DISTANCE = builder.comment("Maximum camera-to-mob distance in blocks. Walls and floors always hide mutation names.")
                .translation("worldawakened.configuration.mutation_nameplate_distance").defineInRange("mutation_nameplate_distance", 12D, 1D, 64D);
        SHOW_STAGE_TOASTS = builder.define("show_stage_toasts", true);
        SHOW_INVASION_WARNING_OVERLAY = builder.define("show_invasion_warning_overlay", true);
        ASCENSION_MOTION = builder.defineEnum("ascension_motion", Motion.FULL);
        ASCENSION_PARTICLES = builder.define("ascension_particles", true);
        ASCENSION_SOUNDS = builder.define("ascension_sounds", true);
        JOURNAL_POSITION = builder.defineEnum("journal_position", Position.LEFT_OF_HOTBAR);
        JOURNAL_X = builder.defineInRange("journal_offset_x", 0, -4096, 4096);
        JOURNAL_Y = builder.defineInRange("journal_offset_y", 0, -4096, 4096);
        STAGE_SECONDS = builder.defineInRange("stage_notification_seconds", 8, 1, 60);
        JOURNAL_KEY = builder.define("journal_show_key", true);
        JOURNAL_UNREAD = builder.define("journal_show_unread", true);
        JOURNAL_PENDING = builder.define("journal_show_ascension", true);
        JOURNAL_PULSE = builder.define("journal_animation", true);
        JOURNAL_PROMPT = builder.define("journal_open_prompt", true);
        builder.pop();
        SPEC = builder.build();
    }
}

