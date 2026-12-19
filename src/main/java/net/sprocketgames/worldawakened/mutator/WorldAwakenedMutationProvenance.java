package net.sprocketgames.worldawakened.mutator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.WorldAwakenedNbt;

public final class WorldAwakenedMutationProvenance {
    public static final String WA_MUTATION_SOURCE_POOL = "WA_MUTATION_SOURCE_POOL";
    public static final String WA_MUTATION_SOURCE_RULES = "WA_MUTATION_SOURCE_RULES";
    public static final String WA_MUTATION_IDS = "WA_MUTATION_IDS";
    public static final String WA_MUTATION_COMPONENTS = "WA_MUTATION_COMPONENTS";
    public static final String WA_MUTATION_STAGE_CONTEXT = "WA_MUTATION_STAGE_CONTEXT";
    public static final String WA_MUTATION_TRACE_ID = "WA_MUTATION_TRACE_ID";
    public static final String WA_MUTATION_FAILED_COMPONENTS = "WA_MUTATION_FAILED_COMPONENTS";
    public static final String WA_MUTATION_DEPTH = "WA_MUTATION_DEPTH";
    public static final String WA_ORIGIN = "WA_ORIGIN";
    public static final String WA_PENDING_SPAWN_ORIGIN = "WA_PENDING_SPAWN_ORIGIN";
    public static final String WA_MUTATION_PIPELINE_PROCESSED = "WA_MUTATION_PIPELINE_PROCESSED";
    public static final String WA_MUTATION_INSTANCE_ID = "WA_MUTATION_INSTANCE_ID";
    public static final String WA_MUTATION_TOTAL_POWER = "WA_MUTATION_TOTAL_POWER";
    public static final String WA_MUTATION_RARITY = "WA_MUTATION_RARITY";
    public static final String WA_MUTATION_RESOLVED_COMPONENTS = "WA_MUTATION_RESOLVED_COMPONENTS";
    public static final String WA_MUTATION_GENERATION_SOURCE = "WA_MUTATION_GENERATION_SOURCE";
    public static final String WA_MUTATION_GENERATED_NAME = "WA_MUTATION_GENERATED_NAME";
    public static final String WA_MUTATION_NAME_DESCRIPTORS = "WA_MUTATION_NAME_DESCRIPTORS";
    public static final String ORIGIN_MUTATOR_SPAWN = "worldawakened:mutator_spawn";
    public static final String ORIGIN_SPAWN_PIPELINE = "worldawakened:spawn_pipeline";

    private WorldAwakenedMutationProvenance() {
    }

    public static boolean hasMutations(CompoundTag tag) {
        return !readIdentifierList(tag, WA_MUTATION_IDS).isEmpty()
                || "generated".equals(tag.getStringOr(WA_MUTATION_GENERATION_SOURCE, ""))
                && !readIdentifierList(tag, WA_MUTATION_COMPONENTS).isEmpty();
    }

    public static void writeProvenance(CompoundTag tag, MutationProvenancePayload payload) {
        if (payload.sourcePoolId().isPresent()) {
            tag.putString(WA_MUTATION_SOURCE_POOL, payload.sourcePoolId().get().toString());
        } else {
            tag.remove(WA_MUTATION_SOURCE_POOL);
        }
        tag.put(WA_MUTATION_SOURCE_RULES, writeIdentifierList(payload.sourceRuleIds()));
        tag.put(WA_MUTATION_IDS, writeIdentifierList(payload.mutationIds()));
        tag.put(WA_MUTATION_COMPONENTS, writeIdentifierList(payload.componentIds()));
        tag.put(WA_MUTATION_RESOLVED_COMPONENTS, writeResolvedComponents(payload.resolvedComponents()));
        tag.put(WA_MUTATION_STAGE_CONTEXT, writeIdentifierList(payload.stageContext()));
        if (!payload.traceId().isBlank()) {
            tag.putString(WA_MUTATION_TRACE_ID, payload.traceId());
        } else {
            tag.remove(WA_MUTATION_TRACE_ID);
        }
        tag.putInt(WA_MUTATION_DEPTH, Math.max(0, payload.mutationDepth()));
        if (!payload.originMarker().isBlank()) {
            tag.putString(WA_ORIGIN, payload.originMarker());
        } else {
            tag.remove(WA_ORIGIN);
        }
        tag.put(WA_MUTATION_FAILED_COMPONENTS, writeComponentFailures(payload.failedComponents()));
        if (!payload.instanceId().isBlank()) tag.putString(WA_MUTATION_INSTANCE_ID, payload.instanceId());
        else tag.remove(WA_MUTATION_INSTANCE_ID);
        tag.putInt(WA_MUTATION_TOTAL_POWER, Math.max(0, payload.totalPower()));
        payload.rarityId().ifPresentOrElse(value -> tag.putString(WA_MUTATION_RARITY, value.toString()),
                () -> tag.remove(WA_MUTATION_RARITY));
        if (!payload.generationSource().isBlank()) tag.putString(WA_MUTATION_GENERATION_SOURCE, payload.generationSource());
        else tag.remove(WA_MUTATION_GENERATION_SOURCE);
        if (!payload.generatedName().isBlank()) tag.putString(WA_MUTATION_GENERATED_NAME, payload.generatedName());
        else tag.remove(WA_MUTATION_GENERATED_NAME);
        tag.put(WA_MUTATION_NAME_DESCRIPTORS, writeStringList(payload.generatedNameDescriptors()));
    }

    public static MutationProvenanceView read(CompoundTag tag) {
        Optional<Identifier> sourcePoolId = WorldAwakenedNbt.readIdentifier(tag.get(WA_MUTATION_SOURCE_POOL));

        List<Identifier> sourceRules = readIdentifierList(tag, WA_MUTATION_SOURCE_RULES);
        List<Identifier> mutationIds = readIdentifierList(tag, WA_MUTATION_IDS);
        List<Identifier> componentIds = readIdentifierList(tag, WA_MUTATION_COMPONENTS);
        List<ResolvedMutationComponent> resolvedComponents = readResolvedComponents(tag, WA_MUTATION_RESOLVED_COMPONENTS);
        List<Identifier> stageContext = readIdentifierList(tag, WA_MUTATION_STAGE_CONTEXT);
        String traceId = tag.getStringOr(WA_MUTATION_TRACE_ID, "");
        int depth = tag.get(WA_MUTATION_DEPTH) instanceof IntTag
                ? Math.max(0, tag.getIntOr(WA_MUTATION_DEPTH, 0))
                : 0;
        String origin = tag.getStringOr(WA_ORIGIN, "");
        List<ComponentFailureEntry> failedComponents = readComponentFailures(tag, WA_MUTATION_FAILED_COMPONENTS);
        String instanceId = tag.getStringOr(WA_MUTATION_INSTANCE_ID, "");
        int totalPower = tag.get(WA_MUTATION_TOTAL_POWER) instanceof IntTag ? Math.max(0, tag.getIntOr(WA_MUTATION_TOTAL_POWER, 0)) : 0;
        Optional<Identifier> rarityId = WorldAwakenedNbt.readIdentifier(tag.get(WA_MUTATION_RARITY));
        String generationSource = tag.get(WA_MUTATION_GENERATION_SOURCE) instanceof StringTag
                ? tag.getStringOr(WA_MUTATION_GENERATION_SOURCE, "") : "curated";
        String generatedName = tag.getStringOr(WA_MUTATION_GENERATED_NAME, "");
        List<String> generatedNameDescriptors = readStringList(tag, WA_MUTATION_NAME_DESCRIPTORS);
        boolean hasProvenance = sourcePoolId.isPresent()
                || !mutationIds.isEmpty()
                || !componentIds.isEmpty()
                || !resolvedComponents.isEmpty()
                || !traceId.isBlank();
        return new MutationProvenanceView(
                hasProvenance,
                sourcePoolId,
                sourceRules,
                mutationIds,
                componentIds,
                resolvedComponents,
                stageContext,
                traceId,
                depth,
                origin,
                failedComponents,
                isPipelineProcessed(tag),
                instanceId,
                totalPower,
                rarityId,
                generationSource,
                generatedName,
                generatedNameDescriptors);
    }

    public static void markPipelineProcessed(CompoundTag tag) {
        tag.putBoolean(WA_MUTATION_PIPELINE_PROCESSED, true);
    }

    public static boolean isPipelineProcessed(CompoundTag tag) {
        return tag.get(WA_MUTATION_PIPELINE_PROCESSED) instanceof ByteTag
                && tag.getBooleanOr(WA_MUTATION_PIPELINE_PROCESSED, false);
    }

    public static void markMutatorSpawnOrigin(CompoundTag tag, int parentDepth) {
        tag.putString(WA_ORIGIN, ORIGIN_MUTATOR_SPAWN);
        tag.putInt(WA_MUTATION_DEPTH, Math.max(1, parentDepth + 1));
    }

    public static void markPendingSpawnOrigin(CompoundTag tag, WorldAwakenedMobSpawnOrigin origin) {
        if (origin == WorldAwakenedMobSpawnOrigin.OTHER) {
            tag.remove(WA_PENDING_SPAWN_ORIGIN);
            return;
        }
        tag.putString(WA_PENDING_SPAWN_ORIGIN, origin.serializedName());
    }

    public static WorldAwakenedMobSpawnOrigin consumePendingSpawnOrigin(CompoundTag tag) {
        if (!(tag.get(WA_PENDING_SPAWN_ORIGIN) instanceof StringTag)) {
            return WorldAwakenedMobSpawnOrigin.OTHER;
        }
        WorldAwakenedMobSpawnOrigin origin =
                WorldAwakenedMobSpawnOrigin.fromSerializedName(tag.getStringOr(WA_PENDING_SPAWN_ORIGIN, ""));
        tag.remove(WA_PENDING_SPAWN_ORIGIN);
        return origin;
    }

    public static boolean isRecursionBlocked(CompoundTag tag) {
        if (!(tag.get(WA_ORIGIN) instanceof StringTag)) {
            return false;
        }
        String origin = tag.getStringOr(WA_ORIGIN, "");
        if (!ORIGIN_MUTATOR_SPAWN.equals(origin)) {
            return false;
        }
        int depth = tag.get(WA_MUTATION_DEPTH) instanceof IntTag ? Math.max(0, tag.getIntOr(WA_MUTATION_DEPTH, 0)) : 0;
        return depth >= 1;
    }

    public static int mutationDepth(CompoundTag tag) {
        if (!(tag.get(WA_MUTATION_DEPTH) instanceof IntTag)) {
            return 0;
        }
        return Math.max(0, tag.getIntOr(WA_MUTATION_DEPTH, 0));
    }

    private static ListTag writeIdentifierList(List<Identifier> ids) {
        ListTag list = new ListTag();
        ids.stream()
                .filter(java.util.Objects::nonNull)
                .map(Identifier::toString)
                .map(StringTag::valueOf)
                .forEach(list::add);
        return list;
    }

    private static ListTag writeStringList(List<String> values) {
        ListTag list = new ListTag();
        values.stream().filter(value -> value != null && !value.isBlank()).map(String::trim)
                .map(StringTag::valueOf).forEach(list::add);
        return list;
    }

    private static List<String> readStringList(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag)) return List.of();
        ListTag list = tag.getListOrEmpty(key);
        List<String> values = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            String value = list.getStringOr(index, "").trim();
            if (!value.isEmpty()) values.add(value);
        }
        return List.copyOf(values);
    }

    private static List<Identifier> readIdentifierList(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag)) {
            return List.of();
        }
        ListTag list = tag.getListOrEmpty(key);
        LinkedHashSet<Identifier> ids = new LinkedHashSet<>();
        for (int index = 0; index < list.size(); index++) {
            WorldAwakenedNbt.readIdentifier(list.get(index)).ifPresent(ids::add);
        }
        return List.copyOf(ids);
    }

    private static ListTag writeComponentFailures(List<ComponentFailureEntry> failures) {
        ListTag list = new ListTag();
        for (ComponentFailureEntry failure : failures) {
            CompoundTag entry = new CompoundTag();
            if (failure.mutatorId().isPresent()) {
                entry.putString("mutator", failure.mutatorId().get().toString());
            }
            entry.putString("component", failure.componentType().toString());
            entry.putString("code", failure.code());
            entry.putString("detail", failure.detail());
            list.add(entry);
        }
        return list;
    }

    private static List<ComponentFailureEntry> readComponentFailures(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag)) {
            return List.of();
        }
        ListTag list = tag.getListOrEmpty(key);
        List<ComponentFailureEntry> failures = new ArrayList<>(list.size());
        for (int index = 0; index < list.size(); index++) {
            if (!(list.get(index) instanceof CompoundTag entry)) continue;
            Identifier componentType = WorldAwakenedNbt.readIdentifier(entry.get("component")).orElse(null);
            if (componentType == null) {
                continue;
            }
            Optional<Identifier> mutatorId = WorldAwakenedNbt.readIdentifier(entry.get("mutator"));
            String code = entry.getStringOr("code", "");
            String detail = entry.getStringOr("detail", "");
            failures.add(new ComponentFailureEntry(mutatorId, componentType, code, detail));
        }
        failures.sort(Comparator
                .comparing((ComponentFailureEntry entry) -> entry.mutatorId().map(Identifier::toString).orElse(""))
                .thenComparing(entry -> entry.componentType().toString())
                .thenComparing(ComponentFailureEntry::code)
                .thenComparing(ComponentFailureEntry::detail));
        return List.copyOf(failures);
    }

    private static ListTag writeResolvedComponents(List<ResolvedMutationComponent> components) {
        ListTag list = new ListTag();
        for (ResolvedMutationComponent component : components) {
            CompoundTag entry = new CompoundTag();
            entry.putString("source", component.sourceEffectId().toString());
            entry.putString("type", component.componentType().toString());
            entry.putString("parameters", component.parameters().toString());
            entry.putInt("power", Math.max(0, component.power()));
            list.add(entry);
        }
        return list;
    }

    private static List<ResolvedMutationComponent> readResolvedComponents(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag)) {
            return List.of();
        }
        ListTag list = tag.getListOrEmpty(key);
        List<ResolvedMutationComponent> components = new ArrayList<>(list.size());
        for (int index = 0; index < list.size(); index++) {
            if (!(list.get(index) instanceof CompoundTag entry)) continue;
            Identifier source = WorldAwakenedNbt.readIdentifier(entry.get("source")).orElse(null);
            Identifier type = WorldAwakenedNbt.readIdentifier(entry.get("type")).orElse(null);
            if (source == null || type == null || !(entry.get("parameters") instanceof StringTag)) {
                continue;
            }
            try {
                if (!JsonParser.parseString(entry.getStringOr("parameters", "")).isJsonObject()) {
                    continue;
                }
                JsonObject parameters = JsonParser.parseString(entry.getStringOr("parameters", "")).getAsJsonObject();
                components.add(new ResolvedMutationComponent(
                        source, type, parameters, Math.max(0, entry.getIntOr("power", 0))));
            } catch (RuntimeException ignored) {
                // Older or externally edited entity data must not prevent an entity from loading.
            }
        }
        return List.copyOf(components);
    }

    public record MutationProvenancePayload(
            Optional<Identifier> sourcePoolId,
            List<Identifier> sourceRuleIds,
            List<Identifier> mutationIds,
            List<Identifier> componentIds,
            List<ResolvedMutationComponent> resolvedComponents,
            List<Identifier> stageContext,
            String traceId,
            int mutationDepth,
            String originMarker,
            List<ComponentFailureEntry> failedComponents,
            String instanceId,
            int totalPower,
            Optional<Identifier> rarityId,
            String generationSource,
            String generatedName,
            List<String> generatedNameDescriptors) {
        public MutationProvenancePayload(
                Optional<Identifier> sourcePoolId, List<Identifier> sourceRuleIds,
                List<Identifier> mutationIds, List<Identifier> componentIds,
                List<Identifier> stageContext, String traceId, int mutationDepth,
                String originMarker, List<ComponentFailureEntry> failedComponents) {
            this(sourcePoolId, sourceRuleIds, mutationIds, componentIds, List.of(), stageContext, traceId, mutationDepth,
                    originMarker, failedComponents, "", 0, Optional.empty(), "curated");
        }

        /** Compatibility constructor for persisted-result callers that predate explicit source persistence. */
        public MutationProvenancePayload(
                Optional<Identifier> sourcePoolId, List<Identifier> sourceRuleIds,
                List<Identifier> mutationIds, List<Identifier> componentIds,
                List<ResolvedMutationComponent> resolvedComponents, List<Identifier> stageContext,
                String traceId, int mutationDepth, String originMarker, List<ComponentFailureEntry> failedComponents,
                String instanceId, int totalPower, Optional<Identifier> rarityId) {
            this(sourcePoolId, sourceRuleIds, mutationIds, componentIds, resolvedComponents, stageContext, traceId,
                    mutationDepth, originMarker, failedComponents, instanceId, totalPower, rarityId, "curated");
        }

        public MutationProvenancePayload(
                Optional<Identifier> sourcePoolId, List<Identifier> sourceRuleIds,
                List<Identifier> mutationIds, List<Identifier> componentIds,
                List<ResolvedMutationComponent> resolvedComponents, List<Identifier> stageContext,
                String traceId, int mutationDepth, String originMarker, List<ComponentFailureEntry> failedComponents,
                String instanceId, int totalPower, Optional<Identifier> rarityId, String generationSource) {
            this(sourcePoolId, sourceRuleIds, mutationIds, componentIds, resolvedComponents, stageContext, traceId,
                    mutationDepth, originMarker, failedComponents, instanceId, totalPower, rarityId, generationSource,
                    "", List.of());
        }
    }

    public record ResolvedMutationComponent(
            Identifier sourceEffectId,
            Identifier componentType,
            JsonObject parameters,
            int power) {
        public ResolvedMutationComponent {
            parameters = parameters == null ? new JsonObject() : parameters.deepCopy();
        }
    }

    public record ComponentFailureEntry(
            Optional<Identifier> mutatorId,
            Identifier componentType,
            String code,
            String detail) {
    }

    public record MutationProvenanceView(
            boolean hasProvenance,
            Optional<Identifier> sourcePoolId,
            List<Identifier> sourceRuleIds,
            List<Identifier> mutationIds,
            List<Identifier> componentIds,
            List<ResolvedMutationComponent> resolvedComponents,
            List<Identifier> stageContext,
            String traceId,
            int mutationDepth,
            String originMarker,
            List<ComponentFailureEntry> failedComponents,
            boolean pipelineProcessed,
            String instanceId,
            int totalPower,
            Optional<Identifier> rarityId,
            String generationSource,
            String generatedName,
            List<String> generatedNameDescriptors) {
    }
}
