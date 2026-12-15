package net.sprocketgames.worldawakened.mutator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

class WorldAwakenedMutationProvenanceTest {
    @Test
    void writesAndReadsRequiredProvenanceFields() {
        CompoundTag tag = new CompoundTag();
        WorldAwakenedMutationProvenance.MutationProvenancePayload payload =
                new WorldAwakenedMutationProvenance.MutationProvenancePayload(
                        Optional.of(ResourceLocation.parse("testpack:night_pool")),
                        List.of(ResourceLocation.parse("testpack:night_rule")),
                        List.of(ResourceLocation.parse("testpack:berserker"), ResourceLocation.parse("testpack:bulwark")),
                        List.of(ResourceLocation.parse("worldawakened:max_health_bonus")),
                        List.of(ResourceLocation.parse("testpack:stage_two")),
                        "WA-T123",
                        0,
                        WorldAwakenedMutationProvenance.ORIGIN_SPAWN_PIPELINE,
                        List.of());

        WorldAwakenedMutationProvenance.writeProvenance(tag, payload);
        WorldAwakenedMutationProvenance.MutationProvenanceView read = WorldAwakenedMutationProvenance.read(tag);

        assertTrue(read.hasProvenance());
        assertEquals(Optional.of(ResourceLocation.parse("testpack:night_pool")), read.sourcePoolId());
        assertEquals(List.of(ResourceLocation.parse("testpack:berserker"), ResourceLocation.parse("testpack:bulwark")), read.mutationIds());
        assertEquals(List.of(ResourceLocation.parse("worldawakened:max_health_bonus")), read.componentIds());
        assertEquals(List.of(ResourceLocation.parse("testpack:stage_two")), read.stageContext());
        assertEquals("WA-T123", read.traceId());
    }

    @Test
    void pipelineMarkerAndMutatorOriginSupportRecursionGuard() {
        CompoundTag tag = new CompoundTag();

        WorldAwakenedMutationProvenance.markPipelineProcessed(tag);
        assertTrue(WorldAwakenedMutationProvenance.isPipelineProcessed(tag));

        WorldAwakenedMutationProvenance.markMutatorSpawnOrigin(tag, 0);
        assertEquals(1, WorldAwakenedMutationProvenance.mutationDepth(tag));
        assertTrue(WorldAwakenedMutationProvenance.isRecursionBlocked(tag));
    }

    @Test
    void persistsResolvedComponentParametersRatherThanOnlyDefinitionIds() {
        CompoundTag tag = new CompoundTag();
        JsonObject parameters = new JsonObject();
        parameters.addProperty("damage", 8);
        parameters.addProperty("cooldown_ticks", 300);
        WorldAwakenedMutationProvenance.ResolvedMutationComponent component =
                new WorldAwakenedMutationProvenance.ResolvedMutationComponent(
                        ResourceLocation.parse("testpack:lightning_strike"),
                        ResourceLocation.parse("worldawakened:lightning_package"), parameters, 11);
        parameters.addProperty("damage", 99);

        WorldAwakenedMutationProvenance.writeProvenance(tag,
                new WorldAwakenedMutationProvenance.MutationProvenancePayload(
                        Optional.empty(), List.of(), List.of(component.sourceEffectId()), List.of(component.componentType()),
                        List.of(component), List.of(), "WA-T124", 0,
                        WorldAwakenedMutationProvenance.ORIGIN_SPAWN_PIPELINE, List.of(), "instance", 11,
                        Optional.of(ResourceLocation.parse("worldawakened:rare")), "generated"));

        WorldAwakenedMutationProvenance.MutationProvenanceView read = WorldAwakenedMutationProvenance.read(tag);
        assertEquals(1, read.resolvedComponents().size());
        assertEquals("8", read.resolvedComponents().getFirst().parameters().get("damage").getAsString());
        assertEquals("300", read.resolvedComponents().getFirst().parameters().get("cooldown_ticks").getAsString());
        assertEquals(11, read.resolvedComponents().getFirst().power());
        assertEquals("generated", read.generationSource());
    }

    @Test
    void generatedEffectIdsAreNeverClassifiedAsMissingAuthoredMutators() {
        ResourceLocation effectId = ResourceLocation.parse("testpack:generated_health");
        WorldAwakenedMutationProvenance.ResolvedMutationComponent component =
                new WorldAwakenedMutationProvenance.ResolvedMutationComponent(
                        effectId, ResourceLocation.parse("worldawakened:max_health_bonus"),
                        new JsonObject(), 5);
        CompoundTag tag = new CompoundTag();
        WorldAwakenedMutationProvenance.writeProvenance(tag,
                new WorldAwakenedMutationProvenance.MutationProvenancePayload(
                        Optional.empty(), List.of(), List.of(effectId), List.of(component.componentType()),
                        List.of(component), List.of(), "generated-inspect", 0,
                        WorldAwakenedMutationProvenance.ORIGIN_SPAWN_PIPELINE, List.of(), "instance", 5,
                        Optional.empty(), "generated"));

        WorldAwakenedMutatorService.MutationReferenceInspection inspection =
                WorldAwakenedMutatorService.classifyMutationReferences(
                        WorldAwakenedMutationProvenance.read(tag), Set.of());

        assertTrue(inspection.resolvedAuthoredMutatorIds().isEmpty());
        assertTrue(inspection.missingAuthoredMutatorIds().isEmpty());
        assertEquals(List.of(effectId), inspection.generatedEffectIds());
        assertEquals(List.of(component.componentType()), inspection.generatedResolvedComponents().stream()
                .map(WorldAwakenedMutationProvenance.ResolvedMutationComponent::componentType).toList());
    }

    @Test
    void genuinelyMissingCuratedMutatorsRemainReportedAsMissing() {
        ResourceLocation missing = ResourceLocation.parse("testpack:retired_mutator");
        CompoundTag tag = new CompoundTag();
        WorldAwakenedMutationProvenance.writeProvenance(tag,
                new WorldAwakenedMutationProvenance.MutationProvenancePayload(
                        Optional.empty(), List.of(), List.of(missing), List.of(), List.of(), "curated-inspect", 0,
                        WorldAwakenedMutationProvenance.ORIGIN_SPAWN_PIPELINE, List.of()));

        WorldAwakenedMutatorService.MutationReferenceInspection inspection =
                WorldAwakenedMutatorService.classifyMutationReferences(
                        WorldAwakenedMutationProvenance.read(tag), Set.of());

        assertEquals(List.of(missing), inspection.missingAuthoredMutatorIds());
        assertTrue(inspection.generatedEffectIds().isEmpty());
    }

    @Test
    void persistsGeneratedNameAndDescriptorSnapshotIndependentlyOfFutureDefinitions() {
        CompoundTag tag = new CompoundTag();
        WorldAwakenedMutationProvenance.writeProvenance(tag,
                new WorldAwakenedMutationProvenance.MutationProvenancePayload(
                        Optional.empty(), List.of(), List.of(), List.of(), List.of(), List.of(), "WA-NAME", 0,
                        WorldAwakenedMutationProvenance.ORIGIN_SPAWN_PIPELINE, List.of(), "instance", 8,
                        Optional.empty(), "generated", "Hulking Vampiric Zombie", List.of("Hulking", "Vampiric")));

        WorldAwakenedMutationProvenance.MutationProvenanceView read = WorldAwakenedMutationProvenance.read(tag.copy());
        assertEquals("generated", read.generationSource());
        assertEquals("Hulking Vampiric Zombie", read.generatedName());
        assertEquals(List.of("Hulking", "Vampiric"), read.generatedNameDescriptors());
    }

    @Test
    void pendingSpawnOriginIsConsumedAndCleared() {
        CompoundTag tag = new CompoundTag();

        WorldAwakenedMutationProvenance.markPendingSpawnOrigin(tag, WorldAwakenedMobSpawnOrigin.TRIAL_SPAWNER);

        assertEquals(
                WorldAwakenedMobSpawnOrigin.TRIAL_SPAWNER,
                WorldAwakenedMutationProvenance.consumePendingSpawnOrigin(tag));
        assertEquals(
                WorldAwakenedMobSpawnOrigin.OTHER,
                WorldAwakenedMutationProvenance.consumePendingSpawnOrigin(tag));
        assertFalse(tag.contains(WorldAwakenedMutationProvenance.WA_PENDING_SPAWN_ORIGIN));
    }
}
