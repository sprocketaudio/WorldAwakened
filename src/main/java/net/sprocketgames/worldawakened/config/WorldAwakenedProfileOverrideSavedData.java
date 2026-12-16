package net.sprocketgames.worldawakened.config;

import net.sprocketgames.worldawakened.progression.JournalDefinition;
import net.sprocketgames.worldawakened.narrative.NarrativeDefinition;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
import net.sprocketgames.worldawakened.data.definition.MutationPoolDefinition;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.data.definition.RuleDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition;
import net.sprocketgames.worldawakened.data.definition.LootProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.InvasionProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.IntegrationProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.EntityBossFlagMapDefinition;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;
import net.sprocketgames.worldawakened.generation.EffectGenerationPoolDefinition;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;

public final class WorldAwakenedProfileOverrideSavedData extends SavedData {
    static final SavedDataType<WorldAwakenedProfileOverrideSavedData> TYPE = new SavedDataType<>(
            WorldAwakenedConstants.id("profile_overrides"),
            WorldAwakenedProfileOverrideSavedData::new,
            CompoundTag.CODEC.xmap(WorldAwakenedProfileOverrideSavedData::fromTag, WorldAwakenedProfileOverrideSavedData::toTag));
    private static final Map<ServerLevel, WorldAwakenedProfileOverrideSavedData> TRANSIENT_FALLBACK =
            Collections.synchronizedMap(new WeakHashMap<>());
    private long revision;
    private String profileKind = "standard";
    private int discardedOverrideCount;
    private final Map<Identifier, StageDefinition> stages = new LinkedHashMap<>();
    private final Map<Identifier, TriggerRuleDefinition> triggerRules = new LinkedHashMap<>();
    private final Map<Identifier, MutationPoolDefinition> mutationPools = new LinkedHashMap<>();
    private final Map<Identifier, WorldAwakenedPhaseMutationConfigurationDefinition> phaseMutationConfigurations = new LinkedHashMap<>();
    private final Map<Identifier, RuleDefinition> rules = new LinkedHashMap<>();
    private final Map<Identifier, AscensionRewardDefinition> ascensionRewards = new LinkedHashMap<>();
    private final Map<Identifier, AscensionOfferDefinition> ascensionOffers = new LinkedHashMap<>();
    private final Map<Identifier, MobMutatorDefinition> mobMutators = new LinkedHashMap<>();
    private final Map<Identifier, LootProfileDefinition> lootProfiles = new LinkedHashMap<>();
    private final Map<Identifier, InvasionProfileDefinition> invasionProfiles = new LinkedHashMap<>();
    private final Map<Identifier, IntegrationProfileDefinition> integrationProfiles = new LinkedHashMap<>();
    private final Map<Identifier, EntityBossFlagMapDefinition> entityBossFlags = new LinkedHashMap<>();
    private final Map<Identifier, ConfiguredEffectDefinition> configuredEffects = new LinkedHashMap<>();
    private final Map<Identifier, EffectGenerationPoolDefinition> effectGenerationPools = new LinkedHashMap<>();
    private final Map<Identifier, JournalDefinition> journalEntries = new LinkedHashMap<>();
    private final Map<Identifier, NarrativeDefinition> narratives = new LinkedHashMap<>();
    private final Map<Identifier, RarityDefinition> rarities = new LinkedHashMap<>();

    public static WorldAwakenedProfileOverrideSavedData get(ServerLevel level) {
        ServerLevel storageLevel = level.getServer() != null && level.getServer().overworld() != null
                ? level.getServer().overworld() : level;
        if (storageLevel.getDataStorage() == null) {
            return TRANSIENT_FALLBACK.computeIfAbsent(storageLevel, ignored -> new WorldAwakenedProfileOverrideSavedData());
        }
        return storageLevel.getDataStorage().computeIfAbsent(TYPE);
    }

    static WorldAwakenedProfileOverrideSavedData fromTag(CompoundTag tag) {
        WorldAwakenedProfileOverrideSavedData data = new WorldAwakenedProfileOverrideSavedData();
        data.revision = Math.max(0L, tag.getLongOr("revision", 0L));
        data.profileKind = tag.getStringOr("profile_kind", "standard");
        data.readDefinitions(tag, "stages_json", StageDefinition.CODEC, data.stages, "stage");
        data.readDefinitions(tag, "trigger_rules_json", TriggerRuleDefinition.CODEC, data.triggerRules, "trigger rule");
        data.readDefinitions(tag, "mutation_pools_json", MutationPoolDefinition.CODEC, data.mutationPools, "mutation pool");
        data.readDefinitions(tag, "phase_mutation_configurations_json", WorldAwakenedPhaseMutationConfigurationDefinition.CODEC,
                data.phaseMutationConfigurations, "phase mutation configuration");
        data.readDefinitions(tag, "rules_json", RuleDefinition.CODEC, data.rules, "rule");
        data.readDefinitions(tag, "ascension_rewards_json", AscensionRewardDefinition.CODEC, data.ascensionRewards, "ascension reward");
        data.readDefinitions(tag, "ascension_offers_json", AscensionOfferDefinition.CODEC, data.ascensionOffers, "ascension offer");
        data.readDefinitions(tag, "mob_mutators_json", MobMutatorDefinition.CODEC, data.mobMutators, "mob mutator");
        data.readDefinitions(tag, "loot_profiles_json", LootProfileDefinition.CODEC, data.lootProfiles, "loot profile");
        data.readDefinitions(tag, "invasion_profiles_json", InvasionProfileDefinition.CODEC, data.invasionProfiles, "invasion profile");
        data.readDefinitions(tag, "integration_profiles_json", IntegrationProfileDefinition.CODEC, data.integrationProfiles, "integration profile");
        data.readDefinitions(tag, "entity_boss_flags_json", EntityBossFlagMapDefinition.CODEC, data.entityBossFlags, "entity boss flag map");
        data.readDefinitions(tag, "configured_effects_json", ConfiguredEffectDefinition.CODEC, data.configuredEffects, "configured effect");
        data.readDefinitions(tag, "effect_generation_pools_json", EffectGenerationPoolDefinition.CODEC,
                data.effectGenerationPools, "effect generation pool");
        data.readDefinitions(tag, "journal_entries_json", JournalDefinition.CODEC, data.journalEntries, "journal entry");
        data.readDefinitions(tag, "narratives_json", NarrativeDefinition.CODEC, data.narratives, "narrative");
        data.readDefinitions(tag, "rarities_json", RarityDefinition.CODEC, data.rarities, "rarity");
        return data;
    }

    private <T> void readDefinitions(CompoundTag tag, String key, com.mojang.serialization.Codec<T> codec,
            Map<Identifier, T> target, String kind) {
        if (!tag.contains(key)) return;
        try {
            JsonObject root = JsonParser.parseString(tag.getStringOr(key, "")).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                Identifier id = Identifier.tryParse(entry.getKey());
                T definition = codec.parse(JsonOps.INSTANCE, entry.getValue()).result().orElse(null);
                Identifier definitionId = definitionId(definition);
                if (id != null && definition != null && id.equals(definitionId)) target.put(id, definition);
                else {
                    discardedOverrideCount++;
                    WorldAwakenedMod.LOGGER.warn("Discarded incompatible saved {} {}.", kind, entry.getKey());
                }
            }
        } catch (RuntimeException exception) {
            discardedOverrideCount++;
            WorldAwakenedMod.LOGGER.warn("Discarded malformed saved {} definitions; datapack definitions remain active.", kind, exception);
        }
    }

    private static Identifier definitionId(Object definition) {
        if (definition instanceof StageDefinition value) return value.id();
        if (definition instanceof TriggerRuleDefinition value) return value.id();
        if (definition instanceof MutationPoolDefinition value) return value.id();
        if (definition instanceof WorldAwakenedPhaseMutationConfigurationDefinition value) return value.id();
        if (definition instanceof RuleDefinition value) return value.id();
        if (definition instanceof AscensionRewardDefinition value) return value.id();
        if (definition instanceof AscensionOfferDefinition value) return value.id();
        if (definition instanceof MobMutatorDefinition value) return value.id();
        if (definition instanceof LootProfileDefinition value) return value.id();
        if (definition instanceof InvasionProfileDefinition value) return value.id();
        if (definition instanceof IntegrationProfileDefinition value) return value.id();
        if (definition instanceof EntityBossFlagMapDefinition value) return value.id();
        if (definition instanceof ConfiguredEffectDefinition value) return value.id();
        if (definition instanceof EffectGenerationPoolDefinition value) return value.id();
        if (definition instanceof JournalDefinition value) return value.id();
        if (definition instanceof NarrativeDefinition value) return value.id();
        if (definition instanceof RarityDefinition value) return value.id();
        return null;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("revision", revision);
        tag.putString("profile_kind", profileKind);
        writeDefinitions(tag, "stages_json", StageDefinition.CODEC, stages);
        writeDefinitions(tag, "trigger_rules_json", TriggerRuleDefinition.CODEC, triggerRules);
        writeDefinitions(tag, "mutation_pools_json", MutationPoolDefinition.CODEC, mutationPools);
        writeDefinitions(tag, "phase_mutation_configurations_json", WorldAwakenedPhaseMutationConfigurationDefinition.CODEC,
                phaseMutationConfigurations);
        writeDefinitions(tag, "rules_json", RuleDefinition.CODEC, rules);
        writeDefinitions(tag, "ascension_rewards_json", AscensionRewardDefinition.CODEC, ascensionRewards);
        writeDefinitions(tag, "ascension_offers_json", AscensionOfferDefinition.CODEC, ascensionOffers);
        writeDefinitions(tag, "mob_mutators_json", MobMutatorDefinition.CODEC, mobMutators);
        writeDefinitions(tag, "loot_profiles_json", LootProfileDefinition.CODEC, lootProfiles);
        writeDefinitions(tag, "invasion_profiles_json", InvasionProfileDefinition.CODEC, invasionProfiles);
        writeDefinitions(tag, "integration_profiles_json", IntegrationProfileDefinition.CODEC, integrationProfiles);
        writeDefinitions(tag, "entity_boss_flags_json", EntityBossFlagMapDefinition.CODEC, entityBossFlags);
        writeDefinitions(tag, "configured_effects_json", ConfiguredEffectDefinition.CODEC, configuredEffects);
        writeDefinitions(tag, "effect_generation_pools_json", EffectGenerationPoolDefinition.CODEC, effectGenerationPools);
        writeDefinitions(tag, "journal_entries_json", JournalDefinition.CODEC, journalEntries);
        writeDefinitions(tag, "narratives_json", NarrativeDefinition.CODEC, narratives);
        writeDefinitions(tag, "rarities_json", RarityDefinition.CODEC, rarities);
        return tag;
    }

    private static <T> void writeDefinitions(CompoundTag tag, String key, com.mojang.serialization.Codec<T> codec,
            Map<Identifier, T> values) {
        JsonObject root = new JsonObject();
        values.forEach((id, definition) -> codec.encodeStart(JsonOps.INSTANCE, definition).result()
                .ifPresent(json -> root.add(id.toString(), json)));
        tag.putString(key, root.toString());
    }

    public long revision() { return revision; }
    public String profileKind() { return profileKind; }
    public int discardedOverrideCount() { return discardedOverrideCount; }
    public Map<Identifier, StageDefinition> stages() { return Map.copyOf(stages); }
    public Map<Identifier, TriggerRuleDefinition> triggerRules() { return Map.copyOf(triggerRules); }
    public Map<Identifier, MutationPoolDefinition> mutationPools() { return Map.copyOf(mutationPools); }
    public Map<Identifier, WorldAwakenedPhaseMutationConfigurationDefinition> phaseMutationConfigurations() { return Map.copyOf(phaseMutationConfigurations); }
    public Map<Identifier, RuleDefinition> rules() { return Map.copyOf(rules); }
    public Map<Identifier, AscensionRewardDefinition> ascensionRewards() { return Map.copyOf(ascensionRewards); }
    public Map<Identifier, AscensionOfferDefinition> ascensionOffers() { return Map.copyOf(ascensionOffers); }
    public Map<Identifier, MobMutatorDefinition> mobMutators() { return Map.copyOf(mobMutators); }
    public Map<Identifier, LootProfileDefinition> lootProfiles() { return Map.copyOf(lootProfiles); }
    public Map<Identifier, InvasionProfileDefinition> invasionProfiles() { return Map.copyOf(invasionProfiles); }
    public Map<Identifier, IntegrationProfileDefinition> integrationProfiles() { return Map.copyOf(integrationProfiles); }
    public Map<Identifier, EntityBossFlagMapDefinition> entityBossFlags() { return Map.copyOf(entityBossFlags); }
    public Map<Identifier, ConfiguredEffectDefinition> configuredEffects() { return Map.copyOf(configuredEffects); }
    public Map<Identifier, EffectGenerationPoolDefinition> effectGenerationPools() { return Map.copyOf(effectGenerationPools); }
    public Map<Identifier, JournalDefinition> journalEntries() { return Map.copyOf(journalEntries); }
    public Map<Identifier, NarrativeDefinition> narratives() { return Map.copyOf(narratives); }
    public Map<Identifier, RarityDefinition> rarities() { return Map.copyOf(rarities); }

    public void put(MutationPoolDefinition definition) {
        mutationPools.put(definition.id(), definition);
        revision++;
        setDirty();
    }

    public void remove(Identifier id) {
        if (mutationPools.remove(id) != null) {
            revision++;
            setDirty();
        }
    }

    public void replaceAll(Map<Identifier, StageDefinition> nextStages,
            Map<Identifier, TriggerRuleDefinition> nextTriggers,
            Map<Identifier, MutationPoolDefinition> nextPools) {
        stages.clear(); stages.putAll(nextStages);
        triggerRules.clear(); triggerRules.putAll(nextTriggers);
        mutationPools.clear(); mutationPools.putAll(nextPools);
        revision++;
        setDirty();
    }

    public void replaceAuthoring(Map<Identifier, StageDefinition> nextStages,
            Map<Identifier, TriggerRuleDefinition> nextTriggers,
            Map<Identifier, MutationPoolDefinition> nextPools,
            Map<Identifier, WorldAwakenedPhaseMutationConfigurationDefinition> nextPhaseMutationConfigurations,
            Map<Identifier, AscensionRewardDefinition> nextRewards,
            Map<Identifier, AscensionOfferDefinition> nextOffers,
            Map<Identifier, MobMutatorDefinition> nextMutators,
            Map<Identifier, LootProfileDefinition> nextLootProfiles,
            Map<Identifier, ConfiguredEffectDefinition> nextConfiguredEffects,
            Map<Identifier, EffectGenerationPoolDefinition> nextEffectGenerationPools,
            Map<Identifier, RarityDefinition> nextRarities, Map<Identifier, NarrativeDefinition> nextNarratives, Map<Identifier, JournalDefinition> nextEntries) {
        stages.clear(); stages.putAll(nextStages);
        triggerRules.clear(); triggerRules.putAll(nextTriggers);
        mutationPools.clear(); mutationPools.putAll(nextPools);
        phaseMutationConfigurations.clear(); phaseMutationConfigurations.putAll(nextPhaseMutationConfigurations);
        ascensionRewards.clear(); ascensionRewards.putAll(nextRewards);
        ascensionOffers.clear(); ascensionOffers.putAll(nextOffers);
        mobMutators.clear(); mobMutators.putAll(nextMutators);
        lootProfiles.clear(); lootProfiles.putAll(nextLootProfiles);
        configuredEffects.clear(); configuredEffects.putAll(nextConfiguredEffects);
        effectGenerationPools.clear(); effectGenerationPools.putAll(nextEffectGenerationPools);
        rarities.clear(); rarities.putAll(nextRarities);
        narratives.clear(); narratives.putAll(nextNarratives);
        journalEntries.clear(); journalEntries.putAll(nextEntries);
        revision++;
        setDirty();
    }

    /** Retains existing world-authored rarity overrides for callers that edit another authoring area. */
    public void replaceAuthoring(Map<Identifier, StageDefinition> nextStages,
            Map<Identifier, TriggerRuleDefinition> nextTriggers,
            Map<Identifier, MutationPoolDefinition> nextPools,
            Map<Identifier, WorldAwakenedPhaseMutationConfigurationDefinition> nextPhaseMutationConfigurations,
            Map<Identifier, AscensionRewardDefinition> nextRewards,
            Map<Identifier, AscensionOfferDefinition> nextOffers,
            Map<Identifier, MobMutatorDefinition> nextMutators,
            Map<Identifier, LootProfileDefinition> nextLootProfiles,
            Map<Identifier, ConfiguredEffectDefinition> nextConfiguredEffects,
            Map<Identifier, EffectGenerationPoolDefinition> nextEffectGenerationPools) {
        replaceAuthoring(nextStages, nextTriggers, nextPools, nextPhaseMutationConfigurations, nextRewards, nextOffers,
                nextMutators, nextLootProfiles, nextConfiguredEffects, nextEffectGenerationPools, rarities, Map.copyOf(narratives),Map.copyOf(journalEntries));
    }

    /** Existing editor callers which do not edit generation definitions retain the current generation authoring. */
    public void replaceAuthoring(Map<Identifier, StageDefinition> nextStages,
            Map<Identifier, TriggerRuleDefinition> nextTriggers,
            Map<Identifier, MutationPoolDefinition> nextPools,
            Map<Identifier, WorldAwakenedPhaseMutationConfigurationDefinition> nextPhaseMutationConfigurations,
            Map<Identifier, AscensionRewardDefinition> nextRewards,
            Map<Identifier, AscensionOfferDefinition> nextOffers,
            Map<Identifier, MobMutatorDefinition> nextMutators,
            Map<Identifier, LootProfileDefinition> nextLootProfiles) {
        replaceAuthoring(nextStages, nextTriggers, nextPools, nextPhaseMutationConfigurations, nextRewards, nextOffers,
                nextMutators, nextLootProfiles, configuredEffects, effectGenerationPools, rarities, Map.copyOf(narratives),Map.copyOf(journalEntries));
    }

    public void replaceProfile(String kind, Map<Identifier, StageDefinition> nextStages,
            Map<Identifier, TriggerRuleDefinition> nextTriggers,
            Map<Identifier, MutationPoolDefinition> nextPools) {
        profileKind = kind;
        replaceAll(nextStages, nextTriggers, nextPools);
    }

    public void replaceCopiedProfile(String kind, net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData copied) {
        rules.clear(); rules.putAll(copied.rules());
        ascensionRewards.clear(); ascensionRewards.putAll(copied.ascensionRewards());
        ascensionOffers.clear(); ascensionOffers.putAll(copied.ascensionOffers());
        mobMutators.clear(); mobMutators.putAll(copied.mobMutators());
        lootProfiles.clear(); lootProfiles.putAll(copied.lootProfiles());
        invasionProfiles.clear(); invasionProfiles.putAll(copied.invasionProfiles());
        integrationProfiles.clear(); integrationProfiles.putAll(copied.integrationProfiles());
        entityBossFlags.clear(); entityBossFlags.putAll(copied.entityBossFlags());
        configuredEffects.clear(); configuredEffects.putAll(copied.configuredEffects());
        effectGenerationPools.clear(); effectGenerationPools.putAll(copied.effectGenerationPools());
        rarities.clear(); rarities.putAll(copied.rarities());
        narratives.clear(); narratives.putAll(copied.narratives());
        journalEntries.clear(); journalEntries.putAll(copied.journalEntries());
        replaceProfile(kind, copied.stages(), copied.triggerRules(), copied.mutationPools());
    }

    public void replaceEmptyProfile(Map<Identifier, MobMutatorDefinition> availableMutators) {
        clearCopiedDefinitions(); mobMutators.putAll(availableMutators);
        replaceProfile("empty", Map.of(), Map.of(), Map.of());
    }

    public void clearCopiedDefinitions() {
        rules.clear(); ascensionRewards.clear(); ascensionOffers.clear(); mobMutators.clear(); lootProfiles.clear();
        invasionProfiles.clear(); integrationProfiles.clear(); entityBossFlags.clear();
        configuredEffects.clear(); effectGenerationPools.clear();
        rarities.clear(); narratives.clear(); journalEntries.clear();
    }
}
