package net.sprocketgames.worldawakened.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionMode;

class WorldAwakenedEditorSettingsTest {
    @Test
    void builtInDefaultsRoundTripThroughNetworkJson() {
        WorldAwakenedEditorSettings defaults = WorldAwakenedEditorSettings.builtInDefaults();

        WorldAwakenedEditorSettings decoded = WorldAwakenedEditorSettings.fromJson(defaults.toJson());

        assertEquals(defaults, decoded);
        assertEquals(2, decoded.effectiveMutationCap());
        assertEquals(3, decoded.maximumGeneratedNameDescriptors());
        assertEquals(3, decoded.maximumGeneratedAscensionNameDescriptors());
        assertEquals(WorldAwakenedProgressionMode.PER_PLAYER, decoded.progressionMode());
    }

    @Test
    void journalTitleSupportsPlainTextAndClearingToTheTranslatedDefault() {
        var json = WorldAwakenedEditorSettings.builtInDefaults().toJson();
        json.remove("journal_title");
        assertEquals("", WorldAwakenedEditorSettings.fromJson(json).journalTitle());
        json.addProperty("journal_title", "  Digital Ascension  ");
        var settings = WorldAwakenedEditorSettings.fromJson(json);
        assertEquals("Digital Ascension", settings.toJson().get("journal_title").getAsString());
        json.addProperty("journal_title", "   ");
        assertEquals("", WorldAwakenedEditorSettings.fromJson(json).journalTitle());
        json.addProperty("journal_title", "a".repeat(64));
        assertTrue(WorldAwakenedEditorSettings.fromJson(json).validationErrors(0.75D, 1.5D).isEmpty());
        for (String invalid : new String[]{"a".repeat(65), "Two\nlines", "\u00a7aGreen"}) {
            json.addProperty("journal_title", invalid);
            assertTrue(WorldAwakenedEditorSettings.fromJson(json).validationErrors(0.75D, 1.5D).stream()
                    .anyMatch(error -> error.contains("Journal title")));
        }
    }

    @Test
    void validatesTheWorldThemeWithoutRequiringClientResources() {
        var json = WorldAwakenedEditorSettings.builtInDefaults().toJson();
        json.remove("ascension_theme");
        assertEquals("worldawakened:default", WorldAwakenedEditorSettings.fromJson(json).ascensionTheme());
        json.addProperty("ascension_theme", "clientpack:sky");
        var settings = WorldAwakenedEditorSettings.fromJson(json);
        assertTrue(settings.validationErrors(0.75D, 1.5D).isEmpty());
        assertEquals("clientpack:sky", settings.toJson().get("ascension_theme").getAsString());
        json.addProperty("ascension_theme", "Invalid Name");
        assertTrue(WorldAwakenedEditorSettings.fromJson(json).validationErrors(0.75D, 1.5D).stream()
                .anyMatch(error -> error.contains("Ascension theme")));
    }

    @Test
    void disablingMultipleMutationsForcesEffectiveCapToOne() {
        WorldAwakenedEditorSettings settings = new WorldAwakenedEditorSettings(
                true, 1.0D, true, 1.0D, false, 8, true, 1.0D, true);

        assertEquals(1, settings.effectiveMutationCap());
        assertTrue(settings.validationErrors(0.75D, 1.5D).isEmpty());
    }

    @Test
    void rejectsOutOfRangeServerDraftValues() {
        WorldAwakenedEditorSettings invalid = new WorldAwakenedEditorSettings(
                true, 2.0D, true, 5.0D, true, 9, true, 0.1D, true);

        var errors = invalid.validationErrors(0.75D, 1.5D);

        assertFalse(errors.isEmpty());
        assertEquals(4, errors.size());
    }

    @Test
    void validatesAndPersistsGeneratedNameDescriptorLimit() {
        WorldAwakenedEditorSettings zero = new WorldAwakenedEditorSettings(
                true, 1.0D, true, 1.0D, true, 2, true, 1.0D, true,
                WorldAwakenedProgressionMode.PER_PLAYER, 0);
        assertEquals(0, WorldAwakenedEditorSettings.fromJson(zero.toJson()).maximumGeneratedNameDescriptors());
        WorldAwakenedEditorSettings invalid = new WorldAwakenedEditorSettings(
                true, 1.0D, true, 1.0D, true, 2, true, 1.0D, true,
                WorldAwakenedProgressionMode.PER_PLAYER, 6);
        assertTrue(invalid.validationErrors(0.75D, 1.5D).stream()
                .anyMatch(error -> error.contains("generated name descriptors")));
    }

    @Test
    void validatesAndPersistsIndependentGeneratedAscensionNameDescriptorLimit() {
        WorldAwakenedEditorSettings settings = new WorldAwakenedEditorSettings(
                true, 1.0D, true, 1.0D, true, 2, true, 1.0D, true,
                WorldAwakenedProgressionMode.PER_PLAYER, 3, 7);
        assertEquals(7, WorldAwakenedEditorSettings.fromJson(settings.toJson())
                .maximumGeneratedAscensionNameDescriptors());
        WorldAwakenedEditorSettings invalid = new WorldAwakenedEditorSettings(
                true, 1.0D, true, 1.0D, true, 2, true, 1.0D, true,
                WorldAwakenedProgressionMode.PER_PLAYER, 3, 11);
        assertTrue(invalid.validationErrors(0.75D, 1.5D).stream()
                .anyMatch(error -> error.contains("generated Ascension name descriptors")));
    }
}
