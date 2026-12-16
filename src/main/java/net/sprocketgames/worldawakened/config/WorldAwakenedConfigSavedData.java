package net.sprocketgames.worldawakened.config;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.ascension.AscensionThemeId;
import net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionMode;

public final class WorldAwakenedConfigSavedData extends SavedData {
    static final SavedDataType<WorldAwakenedConfigSavedData> TYPE = new SavedDataType<>(
            WorldAwakenedConstants.id("native_config"),
            WorldAwakenedConfigSavedData::new,
            CompoundTag.CODEC.xmap(WorldAwakenedConfigSavedData::fromTag, WorldAwakenedConfigSavedData::toTag));
    private static final Map<ServerLevel, WorldAwakenedConfigSavedData> TRANSIENT_FALLBACK =
            Collections.synchronizedMap(new WeakHashMap<>());

    private boolean initialized;
    private long revision;
    private WorldAwakenedEditorSettings settings = WorldAwakenedEditorSettings.builtInDefaults();

    public static WorldAwakenedConfigSavedData get(ServerLevel level) {
        ServerLevel storageLevel = level.getServer() != null && level.getServer().overworld() != null
                ? level.getServer().overworld()
                : level;
        if (storageLevel.getDataStorage() == null) {
            return TRANSIENT_FALLBACK.computeIfAbsent(storageLevel, ignored -> new WorldAwakenedConfigSavedData());
        }
        return storageLevel.getDataStorage().computeIfAbsent(TYPE);
    }

    static WorldAwakenedConfigSavedData fromTag(CompoundTag tag) {
        WorldAwakenedConfigSavedData data = new WorldAwakenedConfigSavedData();
        data.initialized = tag.getBooleanOr("initialized", false);
        data.revision = Math.max(0L, tag.getLongOr("revision", 0L));
        data.settings = new WorldAwakenedEditorSettings(
                tag.getBooleanOr("default_gameplay_enabled", true),
                tag.getDoubleOr("difficulty_intensity", 1.0D),
                tag.getBooleanOr("mutations_enabled", true),
                tag.getDoubleOr("mutation_frequency_multiplier", 1.0D),
                tag.getBooleanOr("allow_multiple_mutations", true),
                tag.getIntOr("maximum_mutations_per_mob", 2),
                tag.getBooleanOr("pressure_events_enabled", true),
                tag.getDoubleOr("event_frequency_multiplier", 1.0D),
                tag.getBooleanOr("ascension_enabled", true),
                WorldAwakenedProgressionMode.parse(tag.getStringOr("progression_mode", ""))
                        .orElse(WorldAwakenedProgressionMode.PER_PLAYER),
                tag.getIntOr("maximum_generated_name_descriptors", 3),
                tag.getIntOr("maximum_generated_ascension_name_descriptors", 3),
                tag.getStringOr("ascension_theme", AscensionThemeId.DEFAULT),
                tag.getStringOr("journal_title", ""));
        return data;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("initialized", initialized);
        tag.putLong("revision", revision);
        tag.putBoolean("default_gameplay_enabled", settings.defaultGameplayEnabled());
        tag.putDouble("difficulty_intensity", settings.difficultyIntensity());
        tag.putBoolean("mutations_enabled", settings.mutationsEnabled());
        tag.putDouble("mutation_frequency_multiplier", settings.mutationFrequencyMultiplier());
        tag.putBoolean("allow_multiple_mutations", settings.allowMultipleMutations());
        tag.putInt("maximum_mutations_per_mob", settings.maximumMutationsPerMob());
        tag.putBoolean("pressure_events_enabled", settings.pressureEventsEnabled());
        tag.putDouble("event_frequency_multiplier", settings.eventFrequencyMultiplier());
        tag.putBoolean("ascension_enabled", settings.ascensionEnabled());
        tag.putString("ascension_theme", settings.ascensionTheme());
        tag.putString("journal_title", settings.journalTitle());
        tag.putString("progression_mode", settings.progressionMode().serializedName());
        tag.putInt("maximum_generated_name_descriptors", settings.maximumGeneratedNameDescriptors());
        tag.putInt("maximum_generated_ascension_name_descriptors", settings.maximumGeneratedAscensionNameDescriptors());
        return tag;
    }

    public boolean initialized() {
        return initialized;
    }

    public long revision() {
        return revision;
    }

    public WorldAwakenedEditorSettings settings() {
        return settings;
    }

    public void initialize(WorldAwakenedEditorSettings initialSettings) {
        if (initialized) {
            return;
        }
        initialized = true;
        revision = 1L;
        settings = initialSettings;
        setDirty();
    }

    public void apply(WorldAwakenedEditorSettings nextSettings) {
        initialized = true;
        revision = Math.max(1L, revision + 1L);
        settings = nextSettings;
        setDirty();
    }
}
