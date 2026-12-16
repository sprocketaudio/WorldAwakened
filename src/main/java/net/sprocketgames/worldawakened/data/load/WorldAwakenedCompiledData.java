package net.sprocketgames.worldawakened.data.load;

import net.sprocketgames.worldawakened.progression.JournalDefinition;
import net.sprocketgames.worldawakened.narrative.NarrativeDefinition;
import java.util.Map;

import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.definition.EntityBossFlagMapDefinition;
import net.sprocketgames.worldawakened.data.definition.IntegrationProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.InvasionProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.LootProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition;
import net.sprocketgames.worldawakened.data.definition.MutationPoolDefinition;
import net.sprocketgames.worldawakened.data.definition.RuleDefinition;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;
import net.sprocketgames.worldawakened.generation.EffectGenerationPoolDefinition;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;
import net.sprocketgames.worldawakened.spawning.selector.WorldAwakenedDataDrivenBossClassifier;

public record WorldAwakenedCompiledData(
        Map<Identifier, StageDefinition> stages,
        Map<Identifier, TriggerRuleDefinition> triggerRules,
        Map<Identifier, RuleDefinition> rules,
        Map<Identifier, AscensionRewardDefinition> ascensionRewards,
        Map<Identifier, AscensionOfferDefinition> ascensionOffers,
        Map<Identifier, MobMutatorDefinition> mobMutators,
        Map<Identifier, MutationPoolDefinition> mutationPools,
        Map<Identifier, LootProfileDefinition> lootProfiles,
        Map<Identifier, InvasionProfileDefinition> invasionProfiles,
        Map<Identifier, IntegrationProfileDefinition> integrationProfiles,
        Map<Identifier, EntityBossFlagMapDefinition> entityBossFlags,
        Map<Identifier, RarityDefinition> rarities,
        Map<Identifier, ConfiguredEffectDefinition> configuredEffects,
        Map<Identifier, EffectGenerationPoolDefinition> effectGenerationPools,
        Map<Identifier, NarrativeDefinition> narratives,
        Map<Identifier, JournalDefinition> journalEntries,
        WorldAwakenedDataDrivenBossClassifier bossClassifier) {
    public WorldAwakenedCompiledData(
            Map<Identifier, StageDefinition> stages, Map<Identifier, TriggerRuleDefinition> triggerRules,
            Map<Identifier, RuleDefinition> rules, Map<Identifier, AscensionRewardDefinition> ascensionRewards,
            Map<Identifier, AscensionOfferDefinition> ascensionOffers, Map<Identifier, MobMutatorDefinition> mobMutators,
            Map<Identifier, MutationPoolDefinition> mutationPools, Map<Identifier, LootProfileDefinition> lootProfiles,
            Map<Identifier, InvasionProfileDefinition> invasionProfiles, Map<Identifier, IntegrationProfileDefinition> integrationProfiles,
            Map<Identifier, EntityBossFlagMapDefinition> entityBossFlags, WorldAwakenedDataDrivenBossClassifier bossClassifier) {
        this(stages, triggerRules, rules, ascensionRewards, ascensionOffers, mobMutators, mutationPools, lootProfiles,
                invasionProfiles, integrationProfiles, entityBossFlags, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), bossClassifier);
    }

    public WorldAwakenedCompiledData(
            Map<Identifier, StageDefinition> stages, Map<Identifier, TriggerRuleDefinition> triggerRules,
            Map<Identifier, RuleDefinition> rules, Map<Identifier, AscensionRewardDefinition> ascensionRewards,
            Map<Identifier, AscensionOfferDefinition> ascensionOffers, Map<Identifier, MobMutatorDefinition> mobMutators,
            Map<Identifier, MutationPoolDefinition> mutationPools, Map<Identifier, LootProfileDefinition> lootProfiles,
            Map<Identifier, InvasionProfileDefinition> invasionProfiles, Map<Identifier, IntegrationProfileDefinition> integrationProfiles,
            Map<Identifier, EntityBossFlagMapDefinition> entityBossFlags, Map<Identifier, RarityDefinition> rarities,
            WorldAwakenedDataDrivenBossClassifier bossClassifier) {
        this(stages, triggerRules, rules, ascensionRewards, ascensionOffers, mobMutators, mutationPools, lootProfiles,
                invasionProfiles, integrationProfiles, entityBossFlags, rarities, Map.of(), Map.of(), Map.of(), Map.of(), bossClassifier);
    }
    public static WorldAwakenedCompiledData empty() {
        return new WorldAwakenedCompiledData(
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                WorldAwakenedDataDrivenBossClassifier.fromMaps(java.util.List.of()));
    }
}

