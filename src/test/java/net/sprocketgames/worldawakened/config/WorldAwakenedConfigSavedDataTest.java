package net.sprocketgames.worldawakened.config;

import static net.sprocketgames.worldawakened.SavedDataTestSupport.roundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionMode;

class WorldAwakenedConfigSavedDataTest {
    @Test
    void persistsSettingsAndMonotonicRevision() {
        WorldAwakenedConfigSavedData data = new WorldAwakenedConfigSavedData();
        WorldAwakenedEditorSettings defaults = WorldAwakenedEditorSettings.builtInDefaults();
        data.initialize(defaults);
        WorldAwakenedEditorSettings changed = new WorldAwakenedEditorSettings(
                false, 1.25D, false, 0.5D, false, 4, false, 2.0D, false,
                WorldAwakenedProgressionMode.PER_PLAYER, 2, 3, "pack:custom", "Digital Ascension");
        data.apply(changed);

        WorldAwakenedConfigSavedData restored = roundTrip(WorldAwakenedConfigSavedData.TYPE, data);

        assertTrue(restored.initialized());
        assertEquals(2L, restored.revision());
        assertEquals(changed, restored.settings());
    }

    @Test
    void legacySavedConfigKeepsGlobalModeUntilOperatorChangesIt() {
        CompoundTag legacy = new CompoundTag();
        legacy.putBoolean("initialized", true);
        WorldAwakenedConfigSavedData restored = WorldAwakenedConfigSavedData.fromTag(legacy);
        assertEquals(WorldAwakenedProgressionMode.PER_PLAYER, restored.settings().progressionMode());
        assertEquals("worldawakened:default", restored.settings().ascensionTheme());
        assertEquals("", restored.settings().journalTitle());
    }
}
