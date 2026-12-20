package net.sprocketgames.worldawakened.progression.trigger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.definition.SourceScope;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;

public final class WorldAwakenedTriggerMatcher {
    private static final Comparator<TriggerRuleDefinition> PRIORITY_ORDER = Comparator
            .comparingInt(TriggerRuleDefinition::priority)
            .reversed()
            .thenComparing(definition -> definition.id().toString());

    private WorldAwakenedTriggerMatcher() {
    }

    public static WorldAwakenedTriggerMatchResult match(
            Collection<TriggerRuleDefinition> rules,
            WorldAwakenedStageRegistry stageRegistry,
            WorldAwakenedTriggerMatchContext context) {
        return compile(rules).match(stageRegistry, context);
    }

    private record Filter(String kind, Identifier id, long day) {
        boolean matches(WorldAwakenedTriggerMatchContext context, Set<Identifier> stages, WorldAwakenedStageRegistry registry) {
            return switch (kind) {
                case "world_day_gte" -> context.worldDay() >= day;
                case "boss_killed" -> context.bossFlagMapMatch();
                case "stage_unlocked" -> id != null && containsStage(stages, registry, id);
                case "stage_locked" -> id != null && !containsStage(stages, registry, id);
                case "current_dimension" -> id != null && id.equals(context.dimensionId());
                case "advancement_completed" -> id != null && context.advancementId().filter(id::equals).isPresent();
                case "entity_type" -> id != null && context.entityId().filter(id::equals).isPresent();
                case "entity_tag" -> id != null && context.entityTags().contains(id);
                case "manual_trigger" -> id != null && context.manualTriggerId().filter(id::equals).isPresent();
                case "item_crafted", "block_placed", "block_broken" -> id != null && context.triggerType().getPath().equals(kind)
                        && context.targetId().filter(id::equals).isPresent();
                default -> false;
            };
        }
    }

    private static Filter compileFilter(JsonElement condition) {
        if (!condition.isJsonObject()) return new Filter("invalid", null, 0);
        JsonObject node = condition.getAsJsonObject();
        if (!isNodeEnabled(node)) return null;
        JsonObject parameters = readParametersObject(node);
        String kind = readType(node).map(id -> id.getPath().toLowerCase(Locale.ROOT)).orElse("invalid");
        if ("world_day_gte".equals(kind)) {
            return readLong(parameters, "value").map(value -> new Filter(kind, null, value))
                    .orElseGet(() -> new Filter("invalid", null, 0));
        }
        Identifier id = switch (kind) {
            case "stage_unlocked", "stage_locked" -> readIdentifier(parameters, "stage").orElse(null);
            case "current_dimension" -> readIdentifier(parameters, "dimension").orElse(null);
            case "advancement_completed" -> readIdentifier(parameters, "advancement").orElse(null);
            case "entity_type" -> readIdentifier(parameters, "entity").orElse(null);
            case "entity_tag" -> readTagSelector(parameters, "tag").orElse(null);
            case "manual_trigger" -> readIdentifier(parameters, "trigger_id").orElse(null);
            case "item_crafted" -> readIdentifier(parameters, "item").orElse(null);
            case "block_placed", "block_broken" -> readIdentifier(parameters, "block").orElse(null);
            default -> null;
        };
        return new Filter(kind, id, 0);
    }

    private record Candidate(TriggerRuleDefinition rule, SourceScope scope, List<Filter> filters, long cooldown) {
        boolean matchesTarget(WorldAwakenedTriggerMatchContext context) {
            if (context.targetedRuleId().isPresent() && !context.targetedRuleId().get().equals(rule.id())) return false;
            if (!WorldAwakenedTriggerTypes.BOSS_KILLED.equals(rule.triggerType())) return true;
            boolean explicit = false;
            for (Filter filter : filters) {
                if (filter.kind().equals("entity_type") || filter.kind().equals("entity_tag")) {
                    explicit = true;
                    if (filter.matches(context, Set.of(), null)) return true;
                }
            }
            return !explicit && context.bossFlagMapMatch();
        }
    }

    static Index compile(Collection<TriggerRuleDefinition> definitions) {
        Map<Identifier, List<Candidate>> types = new java.util.HashMap<>();
        definitions.stream().filter(TriggerRuleDefinition::enabled).sorted(PRIORITY_ORDER).forEach(rule -> {
            List<Filter> filters = rule.conditions().stream().map(WorldAwakenedTriggerMatcher::compileFilter)
                    .filter(java.util.Objects::nonNull).toList();
            types.computeIfAbsent(rule.triggerType(), ignored -> new ArrayList<>()).add(
                    new Candidate(rule, normalizeScope(rule.sourceScope()), filters, cooldownDurationMillis(rule)));
        });
        types.replaceAll((id, rules) -> List.copyOf(rules));
        return new Index(Map.copyOf(types));
    }

    record Index(Map<Identifier, List<Candidate>> byType) {
        // Keep the normal priority order within each advancement. Only explicit, enabled
        // advancement conditions can supply evidence for a historical completion.
        Map<Identifier, Index> advancementRecovery(Set<Identifier> conditionGroups) {
            var type = WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED;
            var buckets = new java.util.LinkedHashMap<Identifier, List<Candidate>>();
            for (var candidate : byType.getOrDefault(type, List.of())) {
                var rule = candidate.rule();
                if (rule.sourceScope() != SourceScope.PLAYER
                        || (!rule.oneShot() && !conditionGroups.contains(rule.id()))) continue;
                for (var filter : candidate.filters()) {
                    if (filter.kind().equals("advancement_completed") && filter.id() != null) {
                        buckets.computeIfAbsent(filter.id(), ignored -> new ArrayList<>()).add(candidate);
                        break;
                    }
                }
            }
            var result = new java.util.LinkedHashMap<Identifier, Index>();
            buckets.forEach((id, candidates) -> result.put(id, new Index(Map.of(type, List.copyOf(candidates)))));
            return java.util.Collections.unmodifiableMap(result);
        }

        boolean needsRecovery(Set<String> consumed) {
            return byType.get(WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED).stream()
                    .anyMatch(candidate -> !candidate.rule().oneShot() || !consumed.contains(candidate.rule().id().toString()));
        }

        boolean accepts(Identifier type) { return byType.containsKey(type); }

        WorldAwakenedTriggerMatchResult match(WorldAwakenedStageRegistry stageRegistry, WorldAwakenedTriggerMatchContext context) {
            List<WorldAwakenedTriggerMatchResult.MatchedRule> matched = new ArrayList<>();
            int evaluated = 0;
            candidateLoop: for (Candidate candidate : byType.getOrDefault(context.triggerType(), List.of())) {
                if (!candidate.matchesTarget(context)) continue;
                evaluated++;
                boolean player = candidate.scope() == SourceScope.PLAYER;
                if (player && !context.hasPlayerContext()) continue;
                Set<Identifier> stages = player ? context.playerStageSnapshot() : context.worldStageSnapshot();
                var state = player ? context.playerTriggerStateSnapshot() : context.worldTriggerStateSnapshot();
                String key = candidate.rule().id().toString();
                if (candidate.cooldown() > 0 && state.cooldowns().getOrDefault(key, 0L) > context.nowMillis()) continue;
                if (candidate.rule().oneShot() && state.consumedOneShotRules().contains(key)) continue;
                for (Filter filter : candidate.filters()) {
                    if (!filter.matches(context, stages, stageRegistry)) continue candidateLoop;
                }
                matched.add(new WorldAwakenedTriggerMatchResult.MatchedRule(candidate.rule(), candidate.scope()));
            }
            return new WorldAwakenedTriggerMatchResult(evaluated, List.copyOf(matched));
        }
    }

    public static long cooldownDurationMillis(TriggerRuleDefinition rule) {
        return cooldownDurationMillis(rule.cooldown());
    }

    private static long cooldownDurationMillis(Optional<JsonElement> cooldown) {
        if (cooldown.isEmpty()) {
            return 0L;
        }

        JsonElement raw = cooldown.get();
        if (raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isNumber()) {
            return Math.max(0L, Math.round(raw.getAsDouble() * 1000.0D));
        }
        if (!raw.isJsonObject()) {
            return 0L;
        }

        JsonObject object = raw.getAsJsonObject();
        if (hasNumeric(object, "milliseconds", "millis", "ms")) {
            return Math.max(0L, readLong(object, "milliseconds", "millis", "ms").orElse(0L));
        }
        if (hasNumeric(object, "seconds", "sec", "s")) {
            return Math.max(0L, readLong(object, "seconds", "sec", "s").orElse(0L) * 1000L);
        }
        if (hasNumeric(object, "minutes", "min", "m")) {
            return Math.max(0L, readLong(object, "minutes", "min", "m").orElse(0L) * 60_000L);
        }
        if (hasNumeric(object, "ticks", "tick")) {
            return Math.max(0L, readLong(object, "ticks", "tick").orElse(0L) * 50L);
        }
        return 0L;
    }

    private static SourceScope normalizeScope(SourceScope scope) {
        return scope == SourceScope.PLAYER ? SourceScope.PLAYER : SourceScope.WORLD;
    }

    private static boolean containsStage(
            Set<Identifier> activeStages,
            WorldAwakenedStageRegistry stageRegistry,
            Identifier requestedId) {
        Optional<Identifier> canonical = stageRegistry.resolveCanonicalId(requestedId);
        if (canonical.isPresent()) {
            return activeStages.contains(canonical.get());
        }
        return activeStages.contains(requestedId);
    }

    private static Optional<Identifier> readType(JsonObject object) {
        return readIdentifier(object, "type");
    }
    private static JsonObject readParametersObject(JsonObject object) {
        if (!object.has("parameters") || !object.get("parameters").isJsonObject()) {
            return new JsonObject();
        }
        return object.getAsJsonObject("parameters");
    }
    private static boolean isNodeEnabled(JsonObject node) {
        if (!node.has("enabled")) {
            return true;
        }
        JsonElement enabled = node.get("enabled");
        if (!enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean()) {
            return true;
        }
        return enabled.getAsBoolean();
    }

    private static Optional<Identifier> readIdentifier(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            String rawValue = object.get(key).getAsString();
            Identifier parsed = parseIdentifier(rawValue);
            if (parsed != null) {
                return Optional.of(parsed);
            }
        }
        return Optional.empty();
    }

    private static Optional<Identifier> readTagSelector(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            String rawValue = object.get(key).getAsString();
            if (rawValue.startsWith("#")) {
                rawValue = rawValue.substring(1);
            }
            Identifier parsed = parseIdentifier(rawValue);
            if (parsed != null) {
                return Optional.of(parsed);
            }
        }
        return Optional.empty();
    }

    private static Identifier parseIdentifier(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Identifier parsed = Identifier.tryParse(raw);
        if (parsed != null) {
            return parsed;
        }
        if (!raw.contains(":")) {
            return Identifier.tryParse("worldawakened:" + raw);
        }
        return null;
    }

    private static boolean hasNumeric(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isNumber()) {
                return true;
            }
        }
        return false;
    }

    private static Optional<Long> readLong(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isNumber()) {
                return Optional.of(object.get(key).getAsLong());
            }
        }
        return Optional.empty();
    }
}
