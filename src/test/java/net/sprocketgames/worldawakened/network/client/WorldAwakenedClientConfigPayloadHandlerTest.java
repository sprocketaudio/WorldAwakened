package net.sprocketgames.worldawakened.network.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentRegistry;

class WorldAwakenedClientConfigPayloadHandlerTest {
    @Test
    void assigningAndClearingThemeLeavesAdvancedOfferDataIntact() {
        JsonObject source = JsonParser.parseString("""
                {"id":"test:offer","display_name":{"translate":"test.offer"},
                 "effect_generation_pool":"test:pool","choice_count":4,"candidate_reward_tags":["test:tag"],
                 "trigger_conditions":[{"type":"test:condition","parameters":{"extra":42}}]}
                """).getAsJsonObject();
        JsonObject edited = WorldAwakenedClientConfigPayloadHandler.withOfferTheme(source, "pack:amber");
        assertEquals("pack:amber", edited.get("theme").getAsString());
        assertFalse(source.has("theme"));
        assertEquals(source, WorldAwakenedClientConfigPayloadHandler.withOfferTheme(edited, ""));
    }

    @Test
    void filterLabelsKeepTheirCompleteReadableTextForMarqueeRendering() {
        assertEquals("Gathering Storm", WorldAwakenedClientConfigPayloadHandler.filterLabel("gathering_storm"));
        assertEquals("The Nether", WorldAwakenedClientConfigPayloadHandler.filterLabel("minecraft:the_nether"));
    }

    @Test
    void probabilityPreviewUsesConditionalAdditionalChance() {
        assertEquals(
                "Theoretical maximum: none 89.00%  |  1 mutation 10.78%  |  2 mutations 0.22% (before runtime scaling, eligibility, and compatibility)",
                WorldAwakenedClientConfigPayloadHandler.distributionSummary(0.11D, 0.02D, 2));
        assertEquals(
                "Theoretical maximum: none 89.00%  |  1 mutation 11.00% (before runtime scaling, eligibility, and compatibility)",
                WorldAwakenedClientConfigPayloadHandler.distributionSummary(0.11D, 1.0D, 1));
    }

    @Test
    void compactProbabilityPreviewKeepsHighMutationCountsReadable() {
        assertEquals(
                "None: 86.00%    1: 13.30%    2: 0.67%    3: 0.03%    4: <0.01%    5: <0.01%",
                WorldAwakenedClientConfigPayloadHandler.compactDistributionSummary(0.14D, 0.05D, 5));
    }

    @Test
    void combinationModeHelpExplainsBothSelectionModels() {
        String tooltip = WorldAwakenedClientConfigPayloadHandler.combinationModeTooltip(false);
        assertTrue(tooltip.contains("Any Compatible"));
        assertTrue(tooltip.contains("any compatible combination"));
        assertTrue(tooltip.contains("Defined"));
        assertTrue(tooltip.contains("Only combinations you've created"));
        assertTrue(tooltip.contains("Additional mutation chance"));
    }

    @Test
    void phasePolicyControlCyclesThroughEveryRuntimePolicy() {
        assertEquals("Cumulative", WorldAwakenedClientConfigPayloadHandler.phasePolicyLabel(0));
        assertEquals("Exclusive", WorldAwakenedClientConfigPayloadHandler.phasePolicyLabel(1));
        assertEquals("Replace", WorldAwakenedClientConfigPayloadHandler.phasePolicyLabel(2));
        assertEquals(1, WorldAwakenedClientConfigPayloadHandler.nextPhasePolicy(0));
        assertEquals(2, WorldAwakenedClientConfigPayloadHandler.nextPhasePolicy(1));
        assertEquals(0, WorldAwakenedClientConfigPayloadHandler.nextPhasePolicy(2));
    }

    @Test
    void mobSecondaryTextKeepsRegistryIdentityVisuallySecondary() {
        assertEquals("minecraft:endermite · Minecraft",
                WorldAwakenedClientConfigPayloadHandler.entitySecondary("minecraft:endermite", "minecraft"));
        assertEquals("examplemod:crystal_beast · Examplemod",
                WorldAwakenedClientConfigPayloadHandler.entitySecondary("examplemod:crystal_beast", "examplemod"));
    }

    @Test
    void ascensionPickerShowsEveryRegisteredEffectButOnlyEnablesLiveHandlers() {
        assertEquals(30, WorldAwakenedClientConfigPayloadHandler.ascensionChoiceEffectCount());
        assertTrue(WorldAwakenedClientConfigPayloadHandler.ascensionChoiceEffectIds().containsAll(
                WorldAwakenedAscensionComponentRegistry.registeredIds().stream()
                        .filter(id -> id.getNamespace().equals("worldawakened"))
                        .map(Object::toString)
                        .collect(Collectors.toSet())));
        assertTrue(WorldAwakenedClientConfigPayloadHandler
                .ascensionChoiceEffectHasLiveRuntimeHandler("worldawakened:max_health_bonus"));
        assertTrue(WorldAwakenedClientConfigPayloadHandler
                .ascensionChoiceEffectHasLiveRuntimeHandler("worldawakened:night_vision_passive"));
        assertTrue(WorldAwakenedClientConfigPayloadHandler
                .ascensionChoiceEffectHasLiveRuntimeHandler("worldawakened:fall_damage_reduction"));
        assertTrue(WorldAwakenedClientConfigPayloadHandler
                .ascensionChoiceEffectHasLiveRuntimeHandler("worldawakened:life_steal_minor"));
    }

    @Test
    void generatedEffectEditorUsesTheSchemaDefaultWhenSelectionWeightIsOmitted() {
        JsonObject definition = new JsonObject();
        assertEquals(1, WorldAwakenedClientConfigPayloadHandler.configuredEffectSelectionWeight(definition));
        definition.addProperty("selection_weight", 7);
        assertEquals(7, WorldAwakenedClientConfigPayloadHandler.configuredEffectSelectionWeight(definition));
    }

    @Test
    void generatedEffectRowsDescribeTheCanonicalConfiguredEffectData() {
        JsonObject definition = new JsonObject();
        definition.addProperty("effect_type", "worldawakened:max_health_bonus");
        definition.addProperty("power", 6);
        definition.addProperty("selection_weight", 4);
        definition.addProperty("name_descriptor", "Hulking");

        String summary = WorldAwakenedClientConfigPayloadHandler.configuredEffectSummary(definition);

        assertTrue(summary.contains("Max Health Bonus"));
        assertTrue(summary.contains("Power 6"));
        assertTrue(summary.contains("Weight 4"));
        assertTrue(summary.contains("Hulking"));
    }

    @Test
    void configuredEffectTypeNeverFallsBackToMaxHealthWhenReopened() {
        JsonObject definition = new JsonObject();
        definition.addProperty("effect_type", "worldawakened:attack_damage_bonus");

        assertEquals("attack_damage_bonus",
                WorldAwakenedClientConfigPayloadHandler.componentTemplate(definition));
    }

    @Test
    void generatedEffectPrimarySettingShowsTheConfiguredGameplayValue() {
        JsonObject health = new JsonObject();
        health.addProperty("effect_type", "worldawakened:max_health_bonus");
        JsonObject parameters = new JsonObject();
        parameters.addProperty("amount", 5);
        health.add("parameters", parameters);

        JsonObject outline = new JsonObject();
        outline.addProperty("effect_type", "worldawakened:glow_style");

        assertEquals("+5 Health", WorldAwakenedClientConfigPayloadHandler.configuredEffectPrimarySetting(health));
        assertEquals("Coloured Outline", WorldAwakenedClientConfigPayloadHandler.configuredEffectPrimarySetting(outline));
    }

    @Test
    void switchingLootProfileTypeBackToTheUntouchedOriginalDraftIsClean() {
        JsonObject definition = new JsonObject();
        definition.addProperty("id", "worldawakened:test");
        definition.addProperty("profile_type", "mob");
        definition.addProperty("enabled", true);
        JsonObject authoring = new JsonObject();
        authoring.addProperty("display_name", "Test profile");
        authoring.addProperty("description", "Test description");
        authoring.addProperty("item_chance", 0.2D);
        com.google.gson.JsonArray targets = new com.google.gson.JsonArray();
        targets.add("minecraft:zombie");
        authoring.add("target_entities", targets);
        definition.add("authoring", authoring);

        WorldAwakenedClientConfigPayloadHandler.LootDraft original =
                new WorldAwakenedClientConfigPayloadHandler.LootDraft(definition);
        WorldAwakenedClientConfigPayloadHandler.LootDraft chest = original.switchType("chest");
        WorldAwakenedClientConfigPayloadHandler.LootDraft restored = chest.switchType("mob");

        assertTrue(chest.dirty);
        assertEquals("chest", chest.type);
        assertFalse(restored.dirty);
        assertEquals("mob", restored.type);
        assertTrue(restored.targets.contains("minecraft:zombie"));
    }

    @Test
    void loweringMaximumMutationsDoesNotEraseTheStoredAdditionalChance() {
        assertEquals(0.0D, WorldAwakenedClientConfigPayloadHandler.effectiveAdditionalMutationChance(1, 0.37D));
        assertEquals(0.37D, WorldAwakenedClientConfigPayloadHandler.effectiveAdditionalMutationChance(3, 0.37D));
        assertTrue(WorldAwakenedClientConfigPayloadHandler.additionalMutationChanceTooltip(1)
                .contains("preserved"));
    }

    @Test
    void generatedTabRoundTripIsCleanUnlessGenerationDataActuallyChanged() {
        assertTrue(WorldAwakenedClientConfigPayloadHandler.generationSourceIsDirty(
                "curated", "generated", false));
        assertFalse(WorldAwakenedClientConfigPayloadHandler.generationSourceIsDirty(
                "curated", "curated", false));
        assertTrue(WorldAwakenedClientConfigPayloadHandler.generationSourceIsDirty(
                "curated", "curated", true));
    }
}
