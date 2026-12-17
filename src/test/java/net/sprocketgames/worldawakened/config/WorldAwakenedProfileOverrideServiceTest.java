package net.sprocketgames.worldawakened.config;

import static net.sprocketgames.worldawakened.SavedDataTestSupport.roundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.definition.MutationPoolDefinition;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.data.definition.StageUnlockPolicy;
import net.sprocketgames.worldawakened.data.definition.SourceScope;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.data.definition.RuleDefinition;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedValidationSummary;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;
import net.sprocketgames.worldawakened.generation.EffectGenerationPoolDefinition;
import net.sprocketgames.worldawakened.spawning.selector.WorldAwakenedDataDrivenBossClassifier;

class WorldAwakenedProfileOverrideServiceTest {
    private static final Identifier POOL_ID = Identifier.parse("test:pool");
    private static final Identifier MUTATOR_ID = Identifier.parse("test:mutator");

    @AfterEach
    void reset() {
        WorldAwakenedProfileOverrideService.unbind();
    }

    @Test
    void savedOverridesRoundTripThroughNbt() {
        WorldAwakenedProfileOverrideSavedData data = new WorldAwakenedProfileOverrideSavedData();
        data.put(pool(0.25D));
        WorldAwakenedProfileOverrideSavedData restored = roundTrip(WorldAwakenedProfileOverrideSavedData.TYPE, data);

        assertEquals(1L, restored.revision());
        assertEquals(0.25D, restored.mutationPools().get(POOL_ID).mutationChance());
    }

    @Test
    void ascensionChoiceAndOfferAuthoringRoundTripTogether() {
        Identifier stageId = Identifier.parse("test:stirring");
        AscensionRewardDefinition reward = ascensionReward("test:steady_heart");
        AscensionOfferDefinition offer = ascensionOffer("test:first_choice", stageId, reward.id());
        WorldAwakenedProfileOverrideSavedData data = new WorldAwakenedProfileOverrideSavedData();

        data.replaceAuthoring(Map.of(stageId, stage(stageId, 10)), Map.of(), Map.of(), Map.of(),
                Map.of(reward.id(), reward), Map.of(offer.id(), offer), Map.of(), Map.of());
        WorldAwakenedProfileOverrideSavedData restored = WorldAwakenedProfileOverrideSavedData.fromTag(
                data.toTag());

        assertEquals(reward.id(), restored.ascensionRewards().get(reward.id()).id());
        assertEquals(List.of(reward.id()), restored.ascensionOffers().get(offer.id()).candidateRewards());
        assertEquals("pack:moon", restored.ascensionOffers().get(offer.id()).theme().orElseThrow().toString());
        assertEquals(1L, restored.revision());
    }

    @Test
    void authoredMutatorRoundTripsWithOtherEditorDefinitions() {
        MobMutatorDefinition mutator = mutator("worldawakened:world/mutators/test");
        WorldAwakenedProfileOverrideSavedData data = new WorldAwakenedProfileOverrideSavedData();

        data.replaceAuthoring(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(mutator.id(), mutator), Map.of());
        WorldAwakenedProfileOverrideSavedData restored = WorldAwakenedProfileOverrideSavedData.fromTag(
                data.toTag());

        assertEquals(mutator.id(), restored.mobMutators().get(mutator.id()).id());
        assertEquals(1L, restored.revision());
    }

    @Test
    void generatedEffectAuthoringRoundTripsWithPoolOverrides() {
        ConfiguredEffectDefinition effect = ConfiguredEffectDefinition.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"id\":\"test:swift\",\"scope\":\"mob_mutation\",\"effect_type\":\"worldawakened:movement_speed_multiplier\",\"parameters\":{\"multiplier\":1.1},\"power\":3,\"selection_weight\":7}")).getOrThrow();
        EffectGenerationPoolDefinition generation = EffectGenerationPoolDefinition.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"id\":\"test:generated\",\"scope\":\"mob_mutation\",\"mode\":\"generated\",\"configured_effects\":[\"test:swift\"],\"combination_sizes\":[{\"size\":1,\"weight\":1}]}")).getOrThrow();
        WorldAwakenedProfileOverrideSavedData data = new WorldAwakenedProfileOverrideSavedData();
        data.replaceAuthoring(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(effect.id(), effect), Map.of(generation.id(), generation));

        WorldAwakenedProfileOverrideSavedData restored = WorldAwakenedProfileOverrideSavedData.fromTag(
                data.toTag());

        assertEquals(7, restored.configuredEffects().get(effect.id()).selectionWeight());
        assertEquals(List.of(effect.id()), restored.effectGenerationPools().get(generation.id()).configuredEffects());
    }

    @Test
    void authoredOfferMayReferenceBundledPhaseAndReward() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        Identifier stageId = Identifier.parse("worldawakened:defaults/stirring");
        AscensionRewardDefinition reward = ascensionReward("worldawakened:defaults/vital_spark");
        AscensionOfferDefinition offer = ascensionOffer("worldawakened:world/first_choice", stageId, reward.id());
        WorldAwakenedDatapackSnapshot source = ascensionSnapshot(stage(stageId, 10), reward);

        var result = WorldAwakenedProfileOverrideService.applyAuthoring(level, 0L, Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(offer.id(), offer), source);

        assertTrue(result.accepted(), result.message());
        assertTrue(WorldAwakenedProfileOverrideService.state().ascensionOffers().containsKey(offer.id()));
    }

    @Test
    void themedOverrideRespectsDatapackRuleGrantsWithoutAddingOrRemovingTriggers() {
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        var reward = ascensionReward("test:reward");
        var json = JsonParser.parseString("""
                {"id":"test:offer","display_name":"Trial","candidate_rewards":["test:reward"],"choice_count":1}
                """).getAsJsonObject();
        var original = AscensionOfferDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        json.addProperty("theme", "pack:embers");
        var themed = AscensionOfferDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var rule = RuleDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"id":"test:grant","conditions":[],"execution_scope":"player",
                 "actions":[{"type":"worldawakened:grant_ascension_offer","parameters":{"offer":"test:offer"}}]}
                """)).getOrThrow();
        WorldAwakenedCompiledData data = new WorldAwakenedCompiledData(Map.of(), Map.of(), Map.of(rule.id(), rule),
                Map.of(reward.id(), reward), Map.of(original.id(), original), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), WorldAwakenedDataDrivenBossClassifier.fromMaps(List.of()));
        var source = new WorldAwakenedDatapackSnapshot(1L, Instant.EPOCH, data, WorldAwakenedValidationSummary.empty());
        var result = WorldAwakenedProfileOverrideService.applyAuthoring(level, 0L, Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(themed.id(), themed), source);
        assertTrue(result.accepted(), result.message());
        assertTrue(WorldAwakenedProfileOverrideService.state().triggerRules().isEmpty());
        assertEquals(themed, WorldAwakenedProfileOverrideService.state().ascensionOffers().get(themed.id()));
    }

    @Test
    void nativeAscensionChoiceRejectsUnsafeEffectAmount() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        AscensionRewardDefinition reward = ascensionReward("worldawakened:world/ascension_reward_unsafe", 100);

        var result = WorldAwakenedProfileOverrideService.applyAuthoring(level, 0L, Map.of(), Map.of(), Map.of(),
                Map.of(reward.id(), reward), Map.of(), snapshotWithoutPool());

        assertFalse(result.accepted());
        assertTrue(result.message().contains("safe editor range"));
    }

    @Test
    void nativeAscensionChoiceAcceptsThreeDistinctLiveEffects() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        AscensionRewardDefinition reward = multiEffectAscensionReward(
                "worldawakened:world/ascension_reward_three", 3);

        var result = WorldAwakenedProfileOverrideService.applyAuthoring(level, 0L, Map.of(), Map.of(), Map.of(),
                Map.of(reward.id(), reward), Map.of(), snapshotWithoutPool());

        assertTrue(result.accepted(), result.message());
        assertEquals(3, WorldAwakenedProfileOverrideService.state().ascensionRewards().get(reward.id()).components().size());
    }

    @Test
    void nativeAscensionChoiceSupportsFourEffects() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        AscensionRewardDefinition reward = multiEffectAscensionReward(
                "worldawakened:world/ascension_reward_four", 4);

        var result = WorldAwakenedProfileOverrideService.applyAuthoring(level, 0L, Map.of(), Map.of(), Map.of(),
                Map.of(reward.id(), reward), Map.of(), snapshotWithoutPool());

        assertTrue(result.accepted(),result.message());
    }

    @Test
    void nativeRegisteredAttributesRepeatWithinTheEditorBudget() {
        for (int count : new int[]{12,13}) {
            ServerLevel level = mock(ServerLevel.class);
            MinecraftServer server = mock(MinecraftServer.class);
            when(level.getServer()).thenReturn(server);
            when(server.overworld()).thenReturn(level);
            var component = """
                    {"type":"worldawakened:attribute_modifier","parameters":{"attribute":"minecraft:luck","amount":0.5}}
                    """;
            var reward = AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("""
                    {"id":"worldawakened:world/ascension_reward_many","display_name":"Many","components":[%s]}
                    """.formatted(String.join(",",java.util.Collections.nCopies(count,component))))).getOrThrow();
            var result = WorldAwakenedProfileOverrideService.applyAuthoring(level,0L,Map.of(),Map.of(),Map.of(),
                    Map.of(reward.id(),reward),Map.of(),snapshotWithoutPool());
            assertEquals(count==12,result.accepted(),result.message());
            if (count>12) assertTrue(result.message().contains("between one and 12"));
        }
    }

    @Test
    void obsoleteSavedPoolShapeIsDiscardedWithoutReplacingDatapackContent() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("revision", 7L);
        tag.putString("mutation_pools_json", """
                {"test:pool":{"schema_version":1,"id":"test:pool","enabled":true,"weight":1,
                "mutation_chance":0.25,"conditions":[],"eligible_dimensions":[],"eligible_biomes":[],
                "eligible_entities":[],"mutators":[{"id":"test:mutator","weight":1}]}}
                """);

        WorldAwakenedProfileOverrideSavedData restored = WorldAwakenedProfileOverrideSavedData.fromTag(tag);

        assertTrue(restored.mutationPools().isEmpty());
        assertEquals(1, restored.discardedOverrideCount());
        assertEquals(7L, restored.revision());
    }

    @Test
    void unifiedSelectionAndCuratedCombinationRoundTripThroughNbt() {
        Identifier secondId = Identifier.parse("test:second");
        JsonObject first = new JsonObject(); first.addProperty("id", MUTATOR_ID.toString()); first.addProperty("weight", 3);
        JsonObject second = new JsonObject(); second.addProperty("id", secondId.toString()); second.addProperty("weight", 1);
        var combination = new MutationPoolDefinition.CuratedCombination(
                Identifier.parse("test:rare_pair"), 7, List.of(MUTATOR_ID, secondId),
                List.of(Identifier.parse("minecraft:zombie")));
        MutationPoolDefinition unified = new MutationPoolDefinition(1, POOL_ID, true,
                new MutationPoolDefinition.MutationSelection(10, 0.11D, 0.02D, 2,
                        MutationPoolDefinition.CombinationMode.CURATED, List.of(combination)),
                false, false, List.of(), Optional.empty(), Optional.empty(), List.of(), List.of(),
                List.of(Identifier.parse("minecraft:zombie")), List.of(first, second));
        WorldAwakenedProfileOverrideSavedData data = new WorldAwakenedProfileOverrideSavedData();
        data.put(unified);

        MutationPoolDefinition restored = WorldAwakenedProfileOverrideSavedData.fromTag(
                data.toTag()).mutationPools().get(POOL_ID);

        assertEquals(0.02D, restored.additionalMutationChance());
        assertEquals(MutationPoolDefinition.CombinationMode.CURATED, restored.combinationMode());
        assertEquals(7, restored.rareCombinations().getFirst().weight());
        assertEquals(List.of(MUTATOR_ID, secondId), restored.rareCombinations().getFirst().mutators());
    }

    @Test
    void applyPublishesOnlyMatchingRevisionAndRevertRestoresSource() {
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        WorldAwakenedDatapackSnapshot source = snapshot(pool(0.10D));

        var applied = WorldAwakenedProfileOverrideService.apply(level, 0L, pool(0.40D), source);
        var stale = WorldAwakenedProfileOverrideService.apply(level, 0L, pool(0.60D), source);
        WorldAwakenedDatapackSnapshot overlaid = WorldAwakenedProfileOverrideService.overlay(source);
        var reverted = WorldAwakenedProfileOverrideService.revert(level, 1L, POOL_ID, source);

        assertTrue(applied.accepted());
        assertFalse(stale.accepted());
        assertEquals(0.40D, overlaid.data().mutationPools().get(POOL_ID).mutationChance());
        assertTrue(reverted.accepted());
        assertEquals(0.10D, WorldAwakenedProfileOverrideService.overlay(source).data().mutationPools().get(POOL_ID).mutationChance());
        assertTrue(stale.message().contains("changed on the server"));
    }

    @Test
    void disablingAndReenablingPoolPreservesItsSettingsAndSavedDefinition() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        MutationPoolDefinition configured = pool(.37D);
        MutationPoolDefinition disabled = withEnabled(configured, false);
        WorldAwakenedDatapackSnapshot source = snapshot(pool(.10D));

        var disabledResult = WorldAwakenedProfileOverrideService.apply(level, 0L, disabled, source);
        MutationPoolDefinition disabledCompiled = WorldAwakenedProfileOverrideService.overlay(source)
                .data().mutationPools().get(POOL_ID);
        CompoundTag persisted = WorldAwakenedProfileOverrideSavedData.get(level).toTag();
        MutationPoolDefinition persistedPool = WorldAwakenedProfileOverrideSavedData.fromTag(persisted)
                .mutationPools().get(POOL_ID);
        var enabledResult = WorldAwakenedProfileOverrideService.apply(level, 1L, withEnabled(persistedPool, true), source);
        MutationPoolDefinition enabledCompiled = WorldAwakenedProfileOverrideService.overlay(source)
                .data().mutationPools().get(POOL_ID);

        assertTrue(disabledResult.accepted());
        assertFalse(disabledCompiled.enabled());
        assertEquals(.37D, disabledCompiled.mutationChance());
        assertFalse(persistedPool.enabled());
        assertEquals(.37D, persistedPool.mutationChance());
        assertTrue(enabledResult.accepted());
        assertTrue(enabledCompiled.enabled());
        assertEquals(.37D, enabledCompiled.mutationChance());
    }

    @Test
    void validationRejectsMissingMutatorAndOutOfRangeChance() {
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(server.overworld()).thenReturn(level);
        MutationPoolDefinition invalid = new MutationPoolDefinition(1, POOL_ID, true,
                new MutationPoolDefinition.MutationSelection(1, 1.5D, 0.0D, 1,
                        MutationPoolDefinition.CombinationMode.ANY_COMPATIBLE, List.of()), false, false,
                List.of(), Optional.empty(), Optional.empty(), List.of(), List.of(), List.of(),
                List.of(JsonParser.parseString("{\"id\":\"test:missing\",\"weight\":0}")));

        List<String> errors = WorldAwakenedProfileOverrideService.validate(server, invalid, snapshot(pool(0.1D)));

        assertTrue(errors.stream().anyMatch(error -> error.contains("100%")));
        assertTrue(errors.stream().anyMatch(error -> error.contains("Unknown mutator")));
        assertTrue(errors.stream().anyMatch(error -> error.contains("weights")));
    }

    @Test
    void disabledBlankDraftCanBeSavedButMustBeCompletedBeforeEnabling() {
        MinecraftServer server = mock(MinecraftServer.class);
        MutationPoolDefinition blankDisabled = new MutationPoolDefinition(1, POOL_ID, false,
                new MutationPoolDefinition.MutationSelection(1, .05D, 0D, 1,
                        MutationPoolDefinition.CombinationMode.ANY_COMPATIBLE, List.of()),
                false, false, List.of(), Optional.empty(), Optional.empty(), List.of(), List.of(), List.of(), List.of());
        MutationPoolDefinition blankEnabled = withEnabled(blankDisabled, true);
        WorldAwakenedDatapackSnapshot source = snapshot(Map.of(), Map.of());

        assertTrue(WorldAwakenedProfileOverrideService.validate(server, blankDisabled, source).isEmpty());
        assertTrue(WorldAwakenedProfileOverrideService.validate(server, blankEnabled, source).stream()
                .anyMatch(error -> error.contains("At least one mutator")));
    }

    @Test
    void directPhaseMutationConfigurationsRetainOrderedPoolGates() {
        Identifier first = Identifier.parse("test:first");
        Identifier second = Identifier.parse("test:second");
        Identifier firstPool = Identifier.parse("test:first_pool");
        Identifier secondPool = Identifier.parse("test:second_pool");
        Map<Identifier, MutationPoolDefinition> pools = new java.util.LinkedHashMap<>();
        pools.put(firstPool, pool(firstPool));
        pools.put(secondPool, pool(secondPool));
        var configuration = new WorldAwakenedPhaseMutationConfigurationDefinition(Identifier.parse("test:ordered"),
                "Ordered phases", "", true, List.of(), List.of(
                        new WorldAwakenedPhaseMutationConfigurationDefinition.Tier(second, secondPool),
                        new WorldAwakenedPhaseMutationConfigurationDefinition.Tier(first, firstPool)));

        WorldAwakenedProfileOverrideService.compilePhaseMutationConfigurations(pools,
                Map.of(configuration.id(), configuration), Map.of(first, stage(first, 10), second, stage(second, 20)));

        assertEquals(List.of("stage_unlocked:test:first", "stage_locked:test:second"), gates(pools.get(firstPool)));
        assertEquals(List.of("stage_unlocked:test:second"), gates(pools.get(secondPool)));
    }

    @Test
    void phaseConfigurationKeepsSpecialisedMobsAheadOfDefaultMobs() {
        Identifier stageId = Identifier.parse("test:gathering_storm");
        Identifier laterStage = Identifier.parse("test:fracture");
        Identifier defaultPool = Identifier.parse("test:default_mobs");
        Identifier specialisedPool = Identifier.parse("test:skeletons");
        Identifier laterPool = Identifier.parse("test:later_default");
        Identifier zombie = Identifier.parse("minecraft:zombie");
        Identifier skeleton = Identifier.parse("minecraft:skeleton");
        Map<Identifier, MutationPoolDefinition> pools = new java.util.LinkedHashMap<>();
        pools.put(defaultPool, pool(defaultPool, List.of(zombie, skeleton)));
        pools.put(specialisedPool, pool(specialisedPool, List.of(skeleton)));
        pools.put(laterPool, pool(laterPool, List.of(zombie, skeleton)));
        var configuration = new WorldAwakenedPhaseMutationConfigurationDefinition(
                Identifier.parse("worldawakened:world/phase_mutations"), "Phase configs", "", true, List.of(), List.of(
                        phaseAssignment(stageId, defaultPool, "Default Mobs", true),
                        phaseAssignment(stageId, specialisedPool, "Skeletons", false),
                        phaseAssignment(laterStage, laterPool, "Default Mobs", true)));

        WorldAwakenedProfileOverrideService.compilePhaseMutationConfigurations(pools,
                Map.of(configuration.id(), configuration), Map.of(stageId, stage(stageId, 10), laterStage, stage(laterStage, 20)));

        assertEquals(List.of(zombie), pools.get(defaultPool).eligibleEntities());
        assertEquals(List.of(skeleton), pools.get(specialisedPool).eligibleEntities());
        assertEquals(List.of("stage_unlocked:test:gathering_storm", "stage_locked:test:fracture"),
                gates(pools.get(defaultPool)));
    }

    @Test
    void phaseMutationConfigurationsPersistAndOverlayAfterAuthoringApply() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null); when(server.levelKeys()).thenReturn(java.util.Set.of());
        Identifier stageId = Identifier.parse("test:phase");
        Identifier poolId = Identifier.parse("test:phase_pool");
        StageDefinition stage = stage(stageId, 10);
        MutationPoolDefinition pool = pool(poolId);
        var configuration = new WorldAwakenedPhaseMutationConfigurationDefinition(
                Identifier.parse("worldawakened:world/phase_mutations"), "Phase configs", "", true, List.of(),
                List.of(phaseAssignment(stageId, poolId, "Default Mobs", true)));
        WorldAwakenedDatapackSnapshot source = snapshot(Map.of(stageId, stage), Map.of(poolId, pool));

        var result = WorldAwakenedProfileOverrideService.applyAuthoring(level, 0L, Map.of(), Map.of(), Map.of(),
                Map.of(configuration.id(), configuration), Map.of(), Map.of(), Map.of(), Map.of(), source);
        CompoundTag saved = WorldAwakenedProfileOverrideSavedData.get(level).toTag();
        WorldAwakenedProfileOverrideSavedData reloaded = WorldAwakenedProfileOverrideSavedData.fromTag(saved);

        assertTrue(result.accepted(), result.message());
        assertTrue(reloaded.phaseMutationConfigurations().containsKey(configuration.id()));
        assertEquals(List.of("stage_unlocked:test:phase"),
                gates(WorldAwakenedProfileOverrideService.overlay(source).data().mutationPools().get(poolId)));
    }

    @Test
    void worldOwnedPoolCanBeCreatedWithoutDatapackSource() {
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.overworld()).thenReturn(level);
        when(level.getDataStorage()).thenReturn(null);
        WorldAwakenedDatapackSnapshot source = snapshotWithoutPool();

        var result = WorldAwakenedProfileOverrideService.apply(level, 0L, pool(0.2D), source);

        assertTrue(result.accepted());
        assertEquals(0.2D, WorldAwakenedProfileOverrideService.overlay(source).data().mutationPools()
                .get(POOL_ID).mutationChance());
    }

    @Test
    void supportedAuthoredStageTriggersValidateAndInvalidScopeFails() {
        MinecraftServer server = mock(MinecraftServer.class);
        Identifier stageId = Identifier.parse("test:awakening");
        StageDefinition stage = stage(stageId, 10);
        List<TriggerRuleDefinition> valid = List.of(
                trigger("day", "world_day_milestone", SourceScope.WORLD, condition("world_day_gte", "value", 3), stageId),
                trigger("dimension", "player_enter_dimension", SourceScope.PLAYER,
                        condition("current_dimension", "dimension", "minecraft:the_nether"), stageId),
                trigger("advancement", "advancement_completed", SourceScope.PLAYER,
                        condition("advancement_completed", "advancement", "minecraft:story/mine_diamond"), stageId),
                trigger("mob", "entity_killed", SourceScope.PLAYER,
                        condition("entity_type", "entity", "minecraft:zombie"), stageId));
        Map<Identifier, TriggerRuleDefinition> triggers = valid.stream().collect(java.util.stream.Collectors.toMap(
                TriggerRuleDefinition::id, value -> value));

        List<String> validErrors = WorldAwakenedProfileOverrideService.validateAuthoring(server, Map.of(stageId, stage),
                triggers, Map.of(), Map.of(), Map.of(), snapshotWithoutPool());
        TriggerRuleDefinition invalid = trigger("bad", "player_enter_dimension", SourceScope.WORLD,
                condition("current_dimension", "dimension", "minecraft:the_nether"), stageId);
        List<String> invalidErrors = WorldAwakenedProfileOverrideService.validateAuthoring(server, Map.of(stageId, stage),
                Map.of(invalid.id(), invalid), Map.of(), Map.of(), Map.of(), snapshotWithoutPool());

        assertTrue(validErrors.isEmpty(), () -> String.join(" | ", validErrors));
        assertTrue(invalidErrors.stream().anyMatch(error -> error.contains("player progression context")));
    }

    @Test
    void copiedStandardBecomesIndependentAuthoredContentAndCanBeReplacedByEmptyProfile() {
        ServerLevel level = mock(ServerLevel.class); MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server); when(server.overworld()).thenReturn(level); when(level.getDataStorage()).thenReturn(null);
        Identifier stageId = Identifier.parse("worldawakened:defaults/stages/stirring");
        MobMutatorDefinition mutator = mock(MobMutatorDefinition.class);
        WorldAwakenedCompiledData standard = new WorldAwakenedCompiledData(Map.of(stageId, stage(stageId, 10)),
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of(MUTATOR_ID, mutator), Map.of(POOL_ID, pool(0.1D)),
                Map.of(), Map.of(), Map.of(), Map.of(), WorldAwakenedDataDrivenBossClassifier.fromMaps(List.of()));

        var copied = WorldAwakenedProfileOverrideService.copyProfile(level, 0L, standard);
        var copiedState = WorldAwakenedProfileOverrideService.state();
        var emptied = WorldAwakenedProfileOverrideService.startEmptyProfile(level, 1L, Map.of(MUTATOR_ID, mutator));
        var state = WorldAwakenedProfileOverrideService.state();

        assertTrue(copied.accepted());
        assertEquals("standard_copy", copiedState.profileKind());
        assertTrue(copiedState.stages().containsKey(stageId));
        assertTrue(copiedState.mutationPools().containsKey(POOL_ID));
        assertTrue(emptied.accepted());
        assertEquals("empty", state.profileKind());
        assertTrue(state.stages().isEmpty());
        assertTrue(state.mutationPools().isEmpty());
        assertTrue(state.mobMutators().containsKey(MUTATOR_ID), "Blank profiles retain the selectable mutator library");
        assertEquals(2L, state.revision());
    }

    private static MutationPoolDefinition pool(double chance) {
        JsonObject mutator = new JsonObject();
        mutator.addProperty("id", MUTATOR_ID.toString());
        mutator.addProperty("weight", 10);
        return new MutationPoolDefinition(1, POOL_ID, true,
                new MutationPoolDefinition.MutationSelection(10, chance, 0.0D, 1,
                        MutationPoolDefinition.CombinationMode.ANY_COMPATIBLE, List.of()),
                false, false, List.of(), Optional.empty(), Optional.empty(), List.of(), List.of(), List.of(), List.of(mutator));
    }

    private static MutationPoolDefinition pool(Identifier id) {
        JsonObject mutator = new JsonObject(); mutator.addProperty("id", MUTATOR_ID.toString()); mutator.addProperty("weight", 1);
        return new MutationPoolDefinition(1, id, true,
                new MutationPoolDefinition.MutationSelection(1, 0.1D, 0.0D, 1,
                        MutationPoolDefinition.CombinationMode.ANY_COMPATIBLE, List.of()), false, false,
                List.of(), Optional.empty(), Optional.empty(), List.of(), List.of(), List.of(), List.of(mutator));
    }

    private static MutationPoolDefinition pool(Identifier id, List<Identifier> entities) {
        MutationPoolDefinition source = pool(id);
        return new MutationPoolDefinition(source.schemaVersion(), source.id(), source.enabled(), source.selection(),
                source.allowFromSpawner(), source.allowFromTrialSpawner(), source.conditions(), source.stageFilters(),
                source.apotheosisTierFilters(), List.of(Identifier.parse("minecraft:overworld")),
                source.eligibleBiomes(), entities, source.mutators());
    }

    private static MutationPoolDefinition withEnabled(MutationPoolDefinition source, boolean enabled) {
        return new MutationPoolDefinition(source.schemaVersion(), source.id(), enabled, source.selection(),
                source.allowFromSpawner(), source.allowFromTrialSpawner(), source.conditions(), source.stageFilters(),
                source.apotheosisTierFilters(), source.eligibleDimensions(), source.eligibleBiomes(),
                source.eligibleEntities(), source.mutators());
    }

    private static WorldAwakenedPhaseMutationConfigurationDefinition.Tier phaseAssignment(Identifier stageId,
            Identifier poolId, String name, boolean defaultConfiguration) {
        return new WorldAwakenedPhaseMutationConfigurationDefinition.Tier(stageId, poolId,
                Optional.of(Identifier.parse("minecraft:overworld")), name, defaultConfiguration, true);
    }

    private static List<String> gates(MutationPoolDefinition pool) {
        return pool.conditions().stream().map(JsonElement -> {
            JsonObject node = JsonElement.getAsJsonObject();
            String type = node.get("type").getAsString().substring("worldawakened:".length());
            return type + ":" + node.getAsJsonObject("parameters").get("stage").getAsString();
        }).toList();
    }

    private static StageDefinition stage(Identifier id, int order) {
        return new StageDefinition(1, id, List.of(), JsonParser.parseString("\"" + id.getPath() + "\""), Optional.empty(),
                Optional.empty(), Optional.empty(), order, true, true, List.of(), Optional.empty(), Optional.of("test"),
                StageUnlockPolicy.CUMULATIVE, false);
    }

    private static TriggerRuleDefinition trigger(String id, String type, SourceScope scope, JsonElement condition,
            Identifier stageId) {
        return new TriggerRuleDefinition(1, Identifier.parse("test:" + id), true, 100,
                Identifier.parse("worldawakened:" + type), scope,
                List.of(condition, condition("stage_locked", "stage", stageId.toString())),
                List.of(condition("unlock_stage", "stage", stageId.toString())), Optional.empty(), true);
    }

    private static JsonElement condition(String type, String parameter, Object value) {
        JsonObject node = new JsonObject(); node.addProperty("type", "worldawakened:" + type); JsonObject parameters = new JsonObject();
        if (value instanceof Number number) parameters.addProperty(parameter, number); else parameters.addProperty(parameter, value.toString());
        node.add("parameters", parameters); return node;
    }

    private static WorldAwakenedDatapackSnapshot snapshot(MutationPoolDefinition pool) {
        WorldAwakenedCompiledData data = new WorldAwakenedCompiledData(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(MUTATOR_ID, mock(MobMutatorDefinition.class)), Map.of(POOL_ID, pool), Map.of(), Map.of(), Map.of(),
                Map.of(), WorldAwakenedDataDrivenBossClassifier.fromMaps(List.of()));
        return new WorldAwakenedDatapackSnapshot(1L, Instant.EPOCH, data, WorldAwakenedValidationSummary.empty());
    }

    private static WorldAwakenedDatapackSnapshot snapshot(Map<Identifier, StageDefinition> stages,
            Map<Identifier, MutationPoolDefinition> pools) {
        WorldAwakenedCompiledData data = new WorldAwakenedCompiledData(stages, Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(MUTATOR_ID, mock(MobMutatorDefinition.class)), pools, Map.of(), Map.of(), Map.of(),
                Map.of(), WorldAwakenedDataDrivenBossClassifier.fromMaps(List.of()));
        return new WorldAwakenedDatapackSnapshot(1L, Instant.EPOCH, data, WorldAwakenedValidationSummary.empty());
    }

    private static WorldAwakenedDatapackSnapshot snapshotWithoutPool() {
        WorldAwakenedCompiledData data = new WorldAwakenedCompiledData(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(MUTATOR_ID, mock(MobMutatorDefinition.class)), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), WorldAwakenedDataDrivenBossClassifier.fromMaps(List.of()));
        return new WorldAwakenedDatapackSnapshot(1L, Instant.EPOCH, data, WorldAwakenedValidationSummary.empty());
    }

    private static AscensionRewardDefinition ascensionReward(String id) {
        return ascensionReward(id, 2);
    }

    private static MobMutatorDefinition mutator(String id) {
        return MobMutatorDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"schema_version":1,"id":"%s","display_name":"Test Mutator","enabled":true,"weight":1,
                "components":[{"type":"worldawakened:max_health_bonus","parameters":{"amount":4}}],
                "max_stack_count":1,"eligible_entities":[],"eligible_entity_tags":[],"excluded_entities":[],
                "excluded_entity_tags":[],"required_conditions":[],"applies_to_bosses":false,
                "applies_to_invaders":false,"application_contexts":["on_spawn"]}
                """.formatted(id))).getOrThrow();
    }

    private static AscensionRewardDefinition ascensionReward(String id, double amount) {
        JsonElement json = JsonParser.parseString("""
                {"schema_version":1,"id":"%s","display_name":"Steady Heart","description":"A permanent benefit.",
                "enabled":true,"components":[{"type":"worldawakened:max_health_bonus","parameters":{"amount":%s}}],
                "tags":[],"offer_weight":1,"requires_conditions":[],"forbidden_conditions":[],"max_rank":1}
                """.formatted(id, amount));
        return AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    private static AscensionRewardDefinition multiEffectAscensionReward(String id, int count) {
        String[] components = {
                "{\"type\":\"worldawakened:max_health_bonus\",\"parameters\":{\"amount\":2}}",
                "{\"type\":\"worldawakened:armor_bonus\",\"parameters\":{\"amount\":1}}",
                "{\"type\":\"worldawakened:attack_damage_bonus\",\"parameters\":{\"amount\":1}}",
                "{\"type\":\"worldawakened:luck_bonus\",\"parameters\":{\"amount\":1}}"
        };
        JsonElement json = JsonParser.parseString("""
                {"schema_version":1,"id":"%s","display_name":"Combined Choice","description":"Several permanent benefits.",
                "enabled":true,"components":[%s],"tags":[],"offer_weight":1,
                "requires_conditions":[],"forbidden_conditions":[],"max_rank":1}
                """.formatted(id, String.join(",", java.util.Arrays.copyOf(components, count))));
        return AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    private static AscensionOfferDefinition ascensionOffer(String id, Identifier stageId, Identifier rewardId) {
        JsonElement json = JsonParser.parseString("""
                {"schema_version":1,"id":"%s","display_name":"First Choice","description":"Choose one.","enabled":true,
                "theme":"pack:moon","trigger_conditions":[],"stage_filters":{"all_of":["%s"]},"candidate_rewards":["%s"],
                "candidate_reward_tags":[],"offer_mode":"explicit_list","weighting_rules":{},"choice_count":1,
                "selection_count":1,"ui_priority":0,"allow_duplicates_across_players":true,
                "offer_repeat_policy":"once_per_player","reward_repeat_policy":"block_all"}
                """.formatted(id, stageId, rewardId));
        return AscensionOfferDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    private static WorldAwakenedDatapackSnapshot ascensionSnapshot(StageDefinition stage,
            AscensionRewardDefinition reward) {
        WorldAwakenedCompiledData data = new WorldAwakenedCompiledData(Map.of(stage.id(), stage), Map.of(), Map.of(),
                Map.of(reward.id(), reward), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                WorldAwakenedDataDrivenBossClassifier.fromMaps(List.of()));
        return new WorldAwakenedDatapackSnapshot(1L, Instant.EPOCH, data, WorldAwakenedValidationSummary.empty());
    }
}
