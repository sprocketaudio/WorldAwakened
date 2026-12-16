package net.sprocketgames.worldawakened.rules.runtime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.SplittableRandom;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.definition.ExecutionScope;
import net.sprocketgames.worldawakened.data.definition.RuleDefinition;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;
public final class WorldAwakenedRuleEngine {
    private static final Comparator<CompiledRule> PRIORITY_ORDER = Comparator
            .comparingInt(CompiledRule::priority)
            .reversed()
            .thenComparing(rule -> rule.id().toString());
    private static final Comparator<CompiledAction> ACTION_ORDER = Comparator
            .comparingInt(CompiledAction::priority)
            .reversed()
            .thenComparingInt(CompiledAction::authoredIndex);
    private static final Set<String> SUPPORTED_CONDITION_PATHS = Set.of(
            "stage_unlocked",
            "stage_locked",
            "ascension_reward_owned",
            "ascension_offer_pending",
            "current_dimension",
            "current_biome",
            "world_day_gte",
            "player_distance_from_spawn",
            "loaded_mod",
            "config_toggle_enabled",
            "entity_type",
            "entity_tag",
            "entity_not_boss",
            "entity_is_mutated",
            "player_count_online",
            "apotheosis_world_tier_compare",
            "random_chance",
            "moon_phase",
            "structure_context",
            "invasion_active",
            "invasion_tag");
    private static final Set<String> SUPPORTED_ACTION_PATHS = Set.of(
            "unlock_stage",
            "lock_stage",
            "grant_narrative",
            "grant_ascension_offer",
            "apply_mutator_pool",
            "apply_stat_profile",
            "inject_loot_profile",
            "trigger_invasion_profile",
            "send_warning_message",
            "drop_reward_table",
            "mark_rule_consumed",
            "set_world_scalar",
            "set_temp_invasion_modifier");
    private WorldAwakenedRuleEngine() {
    }
    public static Set<String> supportedConditionPaths() {
        return SUPPORTED_CONDITION_PATHS;
    }
    public static Set<String> supportedActionPaths() {
        return SUPPORTED_ACTION_PATHS;
    }
    public static List<CompiledRule> compile(Collection<RuleDefinition> rules) {
        return rules.stream()
                .filter(RuleDefinition::enabled)
                .map(WorldAwakenedRuleEngine::compileRule)
                .sorted(PRIORITY_ORDER)
                .toList();
    }
    public static WorldAwakenedRuleEvaluation evaluate(
            Collection<CompiledRule> compiledRules,
            WorldAwakenedStageRegistry stageRegistry,
            WorldAwakenedRuleMatchContext context,
            boolean applyChance) {
        List<CompiledRule> ordered = compiledRules.stream()
                .filter(rule -> context.targetedRuleId().map(id -> id.equals(rule.id())).orElse(true))
                .sorted(PRIORITY_ORDER)
                .toList();
        return evaluateOrdered(ordered, stageRegistry, context, applyChance);
    }

    public static WorldAwakenedRuleEvaluation evaluateOrdered(List<CompiledRule> ordered, WorldAwakenedStageRegistry stageRegistry,
            WorldAwakenedRuleMatchContext context, boolean applyChance) {
        List<WorldAwakenedRuleDecision> decisions = new ArrayList<>(ordered.size());
        List<WorldAwakenedMatchedRule> matched = new ArrayList<>();
        for (CompiledRule rule : ordered) {
            ScopeResolution scopeResolution = resolveScope(rule, context);
            if (!scopeResolution.valid()) {
                decisions.add(new WorldAwakenedRuleDecision(
                        rule,
                        false,
                        Optional.of(scopeResolution.rejectionReason()),
                        scopeResolution.detail(),
                        scopeResolution.stateKey(),
                        OptionalDouble.empty()));
                continue;
            }
            Optional<ConditionFailure> conditionFailure = evaluateConditions(rule, context, stageRegistry, scopeResolution);
            if (conditionFailure.isPresent()) {
                decisions.add(new WorldAwakenedRuleDecision(
                        rule,
                        false,
                        Optional.of(conditionFailure.get().reason()),
                        conditionFailure.get().detail(),
                        scopeResolution.stateKey(),
                        OptionalDouble.empty()));
                continue;
            }
            long cooldownUntil = scopeResolution.stateSnapshot().cooldowns().getOrDefault(scopeResolution.stateKey(), 0L);
            if (cooldownUntil > context.nowMillis()) {
                decisions.add(new WorldAwakenedRuleDecision(
                        rule,
                        false,
                        Optional.of(WorldAwakenedRejectionReason.COOLDOWN_ACTIVE),
                        "cooldown_until=" + cooldownUntil,
                        scopeResolution.stateKey(),
                        OptionalDouble.empty()));
                continue;
            }
            if (scopeResolution.stateSnapshot().consumedRules().contains(scopeResolution.stateKey())) {
                decisions.add(new WorldAwakenedRuleDecision(
                        rule,
                        false,
                        Optional.of(WorldAwakenedRejectionReason.ONE_SHOT_CONSUMED),
                        "rule_marked_consumed",
                        scopeResolution.stateKey(),
                        OptionalDouble.empty()));
                continue;
            }
            double chanceRoll = deterministicRoll(context, rule.id(), "rule_chance", -1);
            if (applyChance && chanceRoll > rule.chance()) {
                decisions.add(new WorldAwakenedRuleDecision(
                        rule,
                        false,
                        Optional.of(WorldAwakenedRejectionReason.CHANCE_ROLL_FAILED),
                        "roll=" + chanceRoll + " chance=" + rule.chance(),
                        scopeResolution.stateKey(),
                        OptionalDouble.of(chanceRoll)));
                continue;
            }
            decisions.add(new WorldAwakenedRuleDecision(
                    rule,
                    true,
                    Optional.empty(),
                    "eligible",
                    scopeResolution.stateKey(),
                    OptionalDouble.of(chanceRoll)));
            matched.add(new WorldAwakenedMatchedRule(rule, scopeResolution.scope(), scopeResolution.stateKey()));
        }
        return new WorldAwakenedRuleEvaluation(ordered.size(), List.copyOf(decisions), List.copyOf(matched));
    }
    private static CompiledRule compileRule(RuleDefinition definition) {
        List<CompiledCondition> conditions = new ArrayList<>(definition.conditions().size());
        for (JsonElement condition : definition.conditions()) {
            if (!condition.isJsonObject()) {
                continue;
            }
            JsonObject conditionNode = condition.getAsJsonObject();
            if (!isNodeEnabled(conditionNode)) {
                continue;
            }
            compileCondition(conditionNode).ifPresent(conditions::add);
        }
        List<CompiledAction> actions = new ArrayList<>(definition.actions().size());
        for (int index = 0; index < definition.actions().size(); index++) {
            JsonElement action = definition.actions().get(index);
            if (!action.isJsonObject()) {
                continue;
            }
            JsonObject actionNode = action.getAsJsonObject();
            if (!isNodeEnabled(actionNode)) {
                continue;
            }
            compileAction(actionNode, index).ifPresent(actions::add);
        }
        actions.sort(ACTION_ORDER);
        return new CompiledRule(
                definition.id(),
                definition.priority(),
                definition.executionScope(),
                definition.chance(),
                cooldownDurationMillis(definition.cooldown()),
                List.copyOf(conditions),
                List.copyOf(actions),
                List.copyOf(definition.tags()));
    }
    private static Optional<CompiledCondition> compileCondition(JsonObject node) {
        Optional<Identifier> typeOpt = readIdentifier(node, "type");
        if (typeOpt.isEmpty()) {
            return Optional.empty();
        }
        JsonObject parameters = readParametersObject(node);
        String path = typeOpt.get().getPath().toLowerCase(Locale.ROOT);
        ConditionKind kind = switch (path) {
            case "stage_unlocked" -> ConditionKind.STAGE_UNLOCKED;
            case "stage_locked" -> ConditionKind.STAGE_LOCKED;
            case "ascension_reward_owned" -> ConditionKind.ASCENSION_REWARD_OWNED;
            case "ascension_offer_pending" -> ConditionKind.ASCENSION_OFFER_PENDING;
            case "current_dimension" -> ConditionKind.CURRENT_DIMENSION;
            case "current_biome" -> ConditionKind.CURRENT_BIOME;
            case "world_day_gte" -> ConditionKind.WORLD_DAY_GTE;
            case "player_distance_from_spawn" -> ConditionKind.PLAYER_DISTANCE_FROM_SPAWN;
            case "loaded_mod" -> ConditionKind.LOADED_MOD;
            case "config_toggle_enabled" -> ConditionKind.CONFIG_TOGGLE_ENABLED;
            case "entity_type" -> ConditionKind.ENTITY_TYPE;
            case "entity_tag" -> ConditionKind.ENTITY_TAG;
            case "entity_not_boss" -> ConditionKind.ENTITY_NOT_BOSS;
            case "entity_is_mutated" -> ConditionKind.ENTITY_IS_MUTATED;
            case "player_count_online" -> ConditionKind.PLAYER_COUNT_ONLINE;
            case "apotheosis_world_tier_compare" -> ConditionKind.APOTHEOSIS_WORLD_TIER_COMPARE;
            case "random_chance" -> ConditionKind.RANDOM_CHANCE;
            case "moon_phase" -> ConditionKind.MOON_PHASE;
            case "structure_context" -> ConditionKind.STRUCTURE_CONTEXT;
            case "invasion_active" -> ConditionKind.INVASION_ACTIVE;
            case "invasion_tag" -> ConditionKind.INVASION_TAG;
            default -> ConditionKind.UNSUPPORTED;
        };
        Optional<Identifier> resourceRef = switch (kind) {
            case STAGE_UNLOCKED, STAGE_LOCKED -> readIdentifier(parameters, "stage");
            case CURRENT_DIMENSION -> readIdentifier(parameters, "dimension");
            case CURRENT_BIOME -> readIdentifier(parameters, "biome");
            case ENTITY_TYPE -> readIdentifier(parameters, "entity");
            case ENTITY_TAG -> readTag(parameters, "tag");
            case ASCENSION_REWARD_OWNED -> readIdentifier(parameters, "reward");
            case ASCENSION_OFFER_PENDING -> readIdentifier(parameters, "offer");
            case INVASION_ACTIVE -> readIdentifier(parameters, "profile_id", "profile");
            default -> Optional.empty();
        };
        Optional<String> text = switch (kind) {
            case LOADED_MOD -> readString(parameters, "mod");
            case CONFIG_TOGGLE_ENABLED -> readString(parameters, "config_gate");
            case STRUCTURE_CONTEXT -> readString(parameters, "structure");
            case APOTHEOSIS_WORLD_TIER_COMPARE -> readString(parameters, "op").map(value -> value.toLowerCase(Locale.ROOT));
            case INVASION_TAG -> readString(parameters, "tag").map(value -> value.toLowerCase(Locale.ROOT));
            default -> Optional.empty();
        };
        OptionalDouble value = switch (kind) {
            case WORLD_DAY_GTE -> readDouble(parameters, "value");
            case RANDOM_CHANCE -> readDouble(parameters, "chance");
            case APOTHEOSIS_WORLD_TIER_COMPARE -> readDouble(parameters, "value", "tier");
            default -> OptionalDouble.empty();
        };
        OptionalDouble min = switch (kind) {
            case PLAYER_DISTANCE_FROM_SPAWN, PLAYER_COUNT_ONLINE -> readDouble(parameters, "min");
            default -> OptionalDouble.empty();
        };
        OptionalDouble max = switch (kind) {
            case PLAYER_DISTANCE_FROM_SPAWN, PLAYER_COUNT_ONLINE -> readDouble(parameters, "max");
            default -> OptionalDouble.empty();
        };
        Set<Integer> ints = switch (kind) {
            case MOON_PHASE -> parseMoonPhases(parameters);
            case APOTHEOSIS_WORLD_TIER_COMPARE -> parseApotheosisTierValues(parameters);
            default -> Set.of();
        };
        if (kind == ConditionKind.APOTHEOSIS_WORLD_TIER_COMPARE && text.isEmpty() && !ints.isEmpty()) {
            text = Optional.of("in");
        }
        return Optional.of(new CompiledCondition(
                typeOpt.get(),
                kind,
                resourceRef,
                text,
                value,
                min,
                max,
                ints));
    }
    private static Optional<CompiledAction> compileAction(JsonObject node, int authoredIndex) {
        Optional<Identifier> typeOpt = readIdentifier(node, "type");
        if (typeOpt.isEmpty()) {
            return Optional.empty();
        }
        JsonObject parameters = readParametersObject(node);
        String path = typeOpt.get().getPath().toLowerCase(Locale.ROOT);
        WorldAwakenedRuleActionKind kind = switch (path) {
            case "unlock_stage" -> WorldAwakenedRuleActionKind.UNLOCK_STAGE;
            case "lock_stage" -> WorldAwakenedRuleActionKind.LOCK_STAGE;
            case "grant_narrative" -> WorldAwakenedRuleActionKind.GRANT_NARRATIVE;
            case "grant_ascension_offer" -> WorldAwakenedRuleActionKind.GRANT_ASCENSION_OFFER;
            case "apply_mutator_pool" -> WorldAwakenedRuleActionKind.APPLY_MUTATOR_POOL;
            case "apply_stat_profile" -> WorldAwakenedRuleActionKind.APPLY_STAT_PROFILE;
            case "inject_loot_profile" -> WorldAwakenedRuleActionKind.INJECT_LOOT_PROFILE;
            case "trigger_invasion_profile" -> WorldAwakenedRuleActionKind.TRIGGER_INVASION_PROFILE;
            case "send_warning_message" -> WorldAwakenedRuleActionKind.SEND_WARNING_MESSAGE;
            case "drop_reward_table" -> WorldAwakenedRuleActionKind.DROP_REWARD_TABLE;
            case "mark_rule_consumed" -> WorldAwakenedRuleActionKind.MARK_RULE_CONSUMED;
            case "set_world_scalar" -> WorldAwakenedRuleActionKind.SET_WORLD_SCALAR;
            case "set_temp_invasion_modifier" -> WorldAwakenedRuleActionKind.SET_TEMP_INVASION_MODIFIER;
            default -> WorldAwakenedRuleActionKind.UNSUPPORTED;
        };
        Optional<Identifier> resourceRef = switch (kind) {
            case UNLOCK_STAGE, LOCK_STAGE -> readIdentifier(parameters, "stage");
            case GRANT_NARRATIVE -> readIdentifier(parameters, "narrative");
            case GRANT_ASCENSION_OFFER -> readIdentifier(parameters, "offer");
            case APPLY_MUTATOR_POOL, APPLY_STAT_PROFILE, INJECT_LOOT_PROFILE, TRIGGER_INVASION_PROFILE, DROP_REWARD_TABLE, SET_TEMP_INVASION_MODIFIER ->
                readIdentifier(parameters, "pool", "profile", "table");
            default -> Optional.empty();
        };
        Optional<String> text = switch (kind) {
            case SEND_WARNING_MESSAGE -> readMessageText(parameters);
            case SET_WORLD_SCALAR -> readString(parameters, "key");
            default -> Optional.empty();
        };
        Optional<String> operator = kind == WorldAwakenedRuleActionKind.SET_WORLD_SCALAR
                ? readString(parameters, "op")
                : Optional.empty();
        OptionalDouble value = kind == WorldAwakenedRuleActionKind.SET_WORLD_SCALAR
                ? readDouble(parameters, "value")
                : OptionalDouble.empty();
        int priority = readInt(node, "priority").orElse(0);
        return Optional.of(new CompiledAction(typeOpt.get(), kind, resourceRef, text, operator, value, priority, authoredIndex));
    }
    private static ScopeResolution resolveScope(CompiledRule rule, WorldAwakenedRuleMatchContext context) {
        ExecutionScope scope = rule.executionScope();
        return switch (scope) {
            case WORLD -> new ScopeResolution(
                    true,
                    scope,
                    context.worldStageSnapshot(),
                    context.worldRuleStateSnapshot(),
                    rule.id().toString(),
                    WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                    "eligible_scope_world");
            case PLAYER -> {
                if (!context.hasPlayerContext()) {
                    yield new ScopeResolution(
                            false,
                            scope,
                            Set.of(),
                            WorldAwakenedRuleStateSnapshot.empty(),
                            rule.id().toString(),
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "player_scope_without_player_context");
                }
                yield new ScopeResolution(
                        true,
                        scope,
                        context.playerStageSnapshot(),
                        context.playerRuleStateSnapshot(),
                        rule.id().toString(),
                        WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                        "eligible_scope_player");
            }
            case ENTITY, SPAWN_EVENT -> {
                if (!context.hasEntityContext()) {
                    yield new ScopeResolution(
                            false,
                            scope,
                            Set.of(),
                            WorldAwakenedRuleStateSnapshot.empty(),
                            rule.id().toString(),
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "entity_scope_without_entity_context");
                }
                String entityScopeKey = context.entityUuid()
                        .map(uuid -> rule.id() + "|entity:" + uuid)
                        .orElse(rule.id() + "|entity:unknown");
                yield new ScopeResolution(
                        true,
                        scope,
                        context.worldStageSnapshot(),
                        context.worldRuleStateSnapshot(),
                        entityScopeKey,
                        WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                        "eligible_scope_entity");
            }
        };
    }
    private static Optional<ConditionFailure> evaluateConditions(
            CompiledRule rule,
            WorldAwakenedRuleMatchContext context,
            WorldAwakenedStageRegistry stageRegistry,
            ScopeResolution scopeResolution) {
        for (int index = 0; index < rule.conditions().size(); index++) {
            CompiledCondition condition = rule.conditions().get(index);
            Optional<ConditionFailure> failure = evaluateCondition(
                    rule,
                    condition,
                    index,
                    context,
                    stageRegistry,
                    scopeResolution);
            if (failure.isPresent()) {
                return failure;
            }
        }
        return Optional.empty();
    }
    private static Optional<ConditionFailure> evaluateCondition(
            CompiledRule rule,
            CompiledCondition condition,
            int index,
            WorldAwakenedRuleMatchContext context,
            WorldAwakenedStageRegistry stageRegistry,
            ScopeResolution scopeResolution) {
        ConditionKind kind = condition.kind();
        return switch (kind) {
            case STAGE_UNLOCKED -> condition.resourceRef()
                    .map(stage -> hasStage(scopeResolution.stageSnapshot(), stageRegistry, stage)
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.STAGE_CONDITION_FAILED,
                                    "stage_unlocked_failed:" + stage)))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.STAGE_CONDITION_FAILED,
                            "stage_unlocked_missing_stage")));
            case STAGE_LOCKED -> condition.resourceRef()
                    .map(stage -> hasStage(scopeResolution.stageSnapshot(), stageRegistry, stage)
                            ? Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.STAGE_CONDITION_FAILED,
                                    "stage_locked_failed:" + stage))
                            : Optional.<ConditionFailure>empty())
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.STAGE_CONDITION_FAILED,
                            "stage_locked_missing_stage")));
            case ASCENSION_REWARD_OWNED -> condition.resourceRef()
                    .map(reward -> context.hasPlayerContext() && context.ownedAscensionRewards().contains(reward)
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                    "ascension_reward_not_owned:" + reward)))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "ascension_reward_missing_ref")));
            case ASCENSION_OFFER_PENDING -> condition.resourceRef()
                    .map(offer -> context.hasPlayerContext() && context.pendingAscensionOffers().contains(offer)
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                    "ascension_offer_not_pending:" + offer)))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "ascension_offer_missing_ref")));
            case CURRENT_DIMENSION -> condition.resourceRef()
                    .map(dimension -> context.dimensionId().equals(dimension)
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                    "dimension_mismatch:" + context.dimensionId())))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "current_dimension_missing_ref")));
            case CURRENT_BIOME -> {
                if (context.biomeId().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.WORLD_CONTEXT_CONDITION_UNAVAILABLE,
                            "biome_unavailable"));
                }
                if (condition.resourceRef().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "current_biome_missing_ref"));
                }
                yield context.biomeId().get().equals(condition.resourceRef().get())
                        ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                "biome_mismatch:" + context.biomeId().get()));
            }
            case WORLD_DAY_GTE -> {
                if (context.worldDay().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.WORLD_CONTEXT_CONDITION_UNAVAILABLE,
                            "world_day_unavailable"));
                }
                if (condition.value().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "world_day_threshold_missing"));
                }
                long day = context.worldDay().getAsLong();
                long threshold = (long) condition.value().getAsDouble();
                yield day >= threshold ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.STAGE_CONDITION_FAILED,
                                "world_day=" + day + " threshold=" + threshold));
            }
            case PLAYER_DISTANCE_FROM_SPAWN -> {
                if (context.playerDistanceFromSpawn().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.WORLD_CONTEXT_CONDITION_UNAVAILABLE,
                            "player_distance_unavailable"));
                }
                double distance = context.playerDistanceFromSpawn().getAsDouble();
                if (condition.min().isPresent() && distance < condition.min().getAsDouble()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "player_distance_below_min:" + distance));
                }
                if (condition.max().isPresent() && distance > condition.max().getAsDouble()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "player_distance_above_max:" + distance));
                }
                yield Optional.empty();
            }
            case LOADED_MOD -> condition.text()
                    .map(modId -> context.loadedMods().contains(modId.toLowerCase(Locale.ROOT))
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.INTEGRATION_INACTIVE,
                                    "loaded_mod_missing:" + modId)))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "loaded_mod_missing_mod_id")));
            case CONFIG_TOGGLE_ENABLED -> condition.text()
                    .map(toggle -> context.configToggles().getOrDefault(toggle, false)
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.CONFIG_GATE_FAILED,
                                    "config_toggle_disabled:" + toggle)))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "config_toggle_missing_key")));
            case ENTITY_TYPE -> {
                if (context.entityTypeId().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "entity_type_without_entity_context"));
                }
                if (condition.resourceRef().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "entity_type_missing_ref"));
                }
                yield context.entityTypeId().get().equals(condition.resourceRef().get())
                        ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                "entity_type_mismatch:" + context.entityTypeId().get()));
            }
            case ENTITY_TAG -> condition.resourceRef()
                    .map(tag -> context.entityTags().contains(tag)
                            ? Optional.<ConditionFailure>empty()
                            : Optional.of(new ConditionFailure(
                                    WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                    "entity_tag_mismatch:" + tag)))
                    .orElseGet(() -> Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "entity_tag_missing_ref")));
            case ENTITY_NOT_BOSS -> context.hasEntityContext() && !context.entityIsBoss()
                    ? Optional.empty()
                    : Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "entity_is_boss_or_missing"));
            case ENTITY_IS_MUTATED -> context.hasEntityContext() && context.entityIsMutated()
                    ? Optional.empty()
                    : Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "entity_not_mutated_or_missing"));
            case PLAYER_COUNT_ONLINE -> {
                int online = context.playerCountOnline();
                if (condition.min().isPresent() && online < condition.min().getAsDouble()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "player_count_below_min:" + online));
                }
                if (condition.max().isPresent() && online > condition.max().getAsDouble()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "player_count_above_max:" + online));
                }
                yield Optional.empty();
            }
            case APOTHEOSIS_WORLD_TIER_COMPARE -> evaluateApotheosisTierCompare(condition, context);
            case RANDOM_CHANCE -> {
                double chance = condition.value().orElse(1.0D);
                double roll = deterministicRoll(context, rule.id(), "condition_random_chance", index);
                yield roll <= chance
                        ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.CHANCE_ROLL_FAILED,
                                "random_chance_roll=" + roll + " threshold=" + chance));
            }
            case MOON_PHASE -> {
                if (context.worldDay().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.WORLD_CONTEXT_CONDITION_UNAVAILABLE,
                            "moon_phase_unavailable"));
                }
                long phase = Math.floorMod(context.worldDay().getAsLong(), 8L);
                yield condition.intValues().contains((int) phase)
                        ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                "moon_phase_mismatch:" + phase));
            }
            case STRUCTURE_CONTEXT -> {
                if (context.structureContext().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.WORLD_CONTEXT_CONDITION_UNAVAILABLE,
                            "structure_context_unavailable"));
                }
                if (condition.text().isEmpty()) {
                    yield Optional.empty();
                }
                yield context.structureContext().get().equals(condition.text().get())
                        ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                "structure_context_mismatch"));
            }
            case INVASION_ACTIVE -> context.invasionActive()
                    ? condition.resourceRef()
                            .map(profileId -> context.invasionProfileId()
                                    .map(active -> active.equals(profileId)
                                            ? Optional.<ConditionFailure>empty()
                                            : Optional.of(new ConditionFailure(
                                                    WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                                    "invasion_profile_mismatch")))
                                    .orElse(Optional.of(new ConditionFailure(
                                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                            "invasion_profile_unavailable"))))
                            .orElse(Optional.empty())
                    : Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "invasion_not_active"));
            case INVASION_TAG -> {
                if (!context.invasionActive()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                            "invasion_not_active"));
                }
                if (condition.text().isEmpty()) {
                    yield Optional.of(new ConditionFailure(
                            WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                            "invasion_tag_missing_tag"));
                }
                yield context.invasionTags().contains(condition.text().get())
                        ? Optional.empty()
                        : Optional.of(new ConditionFailure(
                                WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                                "invasion_tag_mismatch"));
            }
            case UNSUPPORTED -> Optional.of(new ConditionFailure(
                    WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                    "unsupported_condition_type:" + condition.typeId()));
        };
    }

    private static Optional<ConditionFailure> evaluateApotheosisTierCompare(
            CompiledCondition condition,
            WorldAwakenedRuleMatchContext context) {
        if (!context.configToggles().getOrDefault("compat.apotheosis.enabled", false)) {
            return Optional.of(new ConditionFailure(
                    WorldAwakenedRejectionReason.INTEGRATION_INACTIVE,
                    "apotheosis_disabled"));
        }
        if (!context.configToggles().getOrDefault("compat.apotheosis.allow_world_tier_conditions", false)) {
            return Optional.of(new ConditionFailure(
                    WorldAwakenedRejectionReason.CONFIG_GATE_FAILED,
                    "apotheosis_world_tier_conditions_disabled"));
        }
        if (context.apotheosisWorldTier().isEmpty()) {
            return Optional.of(new ConditionFailure(
                    WorldAwakenedRejectionReason.INTEGRATION_INACTIVE,
                    context.apotheosisTierDetail().orElse("apotheosis_tier_provider_unavailable")));
        }
        if (condition.text().isEmpty()) {
            return Optional.of(new ConditionFailure(
                    WorldAwakenedRejectionReason.INVALID_REFERENCED_OBJECT,
                    "apotheosis_world_tier_compare_missing_op"));
        }

        double tier = context.apotheosisWorldTier().getAsDouble();
        String op = condition.text().get().trim().toLowerCase(Locale.ROOT);
        boolean matches = switch (op) {
            case ">", "gt" -> condition.value().isPresent() && tier > condition.value().getAsDouble();
            case ">=", "gte", "ge", "at_least" -> condition.value().isPresent() && tier >= condition.value().getAsDouble();
            case "<", "lt" -> condition.value().isPresent() && tier < condition.value().getAsDouble();
            case "<=", "lte", "le", "at_most" -> condition.value().isPresent() && tier <= condition.value().getAsDouble();
            case "==", "=", "eq", "equal", "equals" -> condition.value().isPresent() && tier == condition.value().getAsDouble();
            case "!=", "<>", "ne", "not_equal" -> condition.value().isPresent() && tier != condition.value().getAsDouble();
            case "in", "one_of", "any_of" -> {
                if (!condition.intValues().isEmpty()) {
                    int roundedTier = (int) Math.round(tier);
                    yield condition.intValues().contains(roundedTier);
                }
                if (condition.value().isPresent()) {
                    yield tier == condition.value().getAsDouble();
                }
                yield false;
            }
            default -> false;
        };
        if (matches) {
            return Optional.empty();
        }
        return Optional.of(new ConditionFailure(
                WorldAwakenedRejectionReason.SELECTOR_MISMATCH,
                "apotheosis_world_tier_compare_failed tier=" + tier + " op=" + op));
    }

    public static boolean hasStage(
            Set<Identifier> activeStages,
            WorldAwakenedStageRegistry stageRegistry,
            Identifier requestedId) {
        Optional<Identifier> canonical = stageRegistry.resolveCanonicalId(requestedId);
        if (canonical.isPresent()) {
            return activeStages.contains(canonical.get());
        }
        return activeStages.contains(requestedId);
    }
    private static double deterministicRoll(
            WorldAwakenedRuleMatchContext context,
            Identifier ruleId,
            String channel,
            int extraIndex) {
        long seed = 0x9E3779B97F4A7C15L;
        seed = mix(seed, context.eventType());
        seed = mix(seed, context.dimensionId().toString());
        seed = mix(seed, context.playerUuid().orElse("<none>"));
        seed = mix(seed, context.entityUuid().orElse("<none>"));
        seed = mix(seed, context.tick());
        seed = mix(seed, ruleId.toString());
        seed = mix(seed, channel);
        seed = mix(seed, extraIndex);
        return new SplittableRandom(seed).nextDouble();
    }
    private static long mix(long seed, String value) {
        long result = seed;
        for (int i = 0; i < value.length(); i++) {
            result ^= value.charAt(i);
            result *= 0x100000001B3L;
            result ^= (result >>> 31);
        }
        return result;
    }
    private static long mix(long seed, long value) {
        long result = seed ^ value;
        result *= 0x100000001B3L;
        result ^= (result >>> 33);
        return result;
    }
    private static Optional<Identifier> readIdentifier(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            Identifier parsed = parseIdentifier(object.get(key).getAsString());
            if (parsed != null) {
                return Optional.of(parsed);
            }
        }
        return Optional.empty();
    }
    private static Optional<Identifier> readTag(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            String value = object.get(key).getAsString();
            if (value.startsWith("#")) {
                value = value.substring(1);
            }
            Identifier parsed = parseIdentifier(value);
            if (parsed != null) {
                return Optional.of(parsed);
            }
        }
        return Optional.empty();
    }
    private static Optional<String> readString(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            String value = object.get(key).getAsString();
            if (!value.isBlank()) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }
    private static OptionalDouble readDouble(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive() || !object.get(key).getAsJsonPrimitive().isNumber()) {
                continue;
            }
            return OptionalDouble.of(object.get(key).getAsDouble());
        }
        return OptionalDouble.empty();
    }
    private static Optional<String> readMessageText(JsonObject object) {
        if (!object.has("message")) {
            return Optional.empty();
        }
        JsonElement message = object.get("message");
        if (message.isJsonPrimitive()) {
            String raw = message.getAsString();
            if (!raw.isBlank()) {
                return Optional.of(raw);
            }
            return Optional.empty();
        }
        return Optional.of(message.toString());
    }
    private static Set<Integer> parseMoonPhases(JsonObject object) {
        Set<Integer> phases = new LinkedHashSet<>();
        if (object.has("phase") && object.get("phase").isJsonPrimitive()) {
            parseMoonPhaseValue(object.get("phase"), phases);
        }
        if (object.has("phases") && object.get("phases").isJsonArray()) {
            for (JsonElement element : object.getAsJsonArray("phases")) {
                parseMoonPhaseValue(element, phases);
            }
        }
        if (phases.isEmpty()) {
            phases.add(0);
        }
        return Set.copyOf(phases);
    }

    private static Set<Integer> parseApotheosisTierValues(JsonObject object) {
        Set<Integer> values = new LinkedHashSet<>();
        readIntArray(object, values, "values", "tiers", "in", "any_of", "one_of");
        return Set.copyOf(values);
    }

    private static void parseMoonPhaseValue(JsonElement raw, Set<Integer> phases) {
        if (raw == null || raw.isJsonNull()) {
            return;
        }
        if (raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isNumber()) {
            phases.add(Math.floorMod(raw.getAsInt(), 8));
            return;
        }
        if (!raw.isJsonPrimitive()) {
            return;
        }
        String value = raw.getAsString().toLowerCase(Locale.ROOT);
        Integer mapped = switch (value) {
            case "full_moon", "full" -> 0;
            case "waning_gibbous" -> 1;
            case "last_quarter" -> 2;
            case "waning_crescent" -> 3;
            case "new_moon", "new" -> 4;
            case "waxing_crescent" -> 5;
            case "first_quarter" -> 6;
            case "waxing_gibbous" -> 7;
            default -> null;
        };
        if (mapped != null) {
            phases.add(mapped);
        }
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
    private static JsonObject readParametersObject(JsonObject node) {
        if (!node.has("parameters") || !node.get("parameters").isJsonObject()) {
            return new JsonObject();
        }
        return node.getAsJsonObject("parameters");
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
    private static Optional<Integer> readInt(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isNumber()) {
                return Optional.of(object.get(key).getAsInt());
            }
        }
        return Optional.empty();
    }

    private static void readIntArray(JsonObject object, Set<Integer> collector, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonArray()) {
                continue;
            }
            for (JsonElement raw : object.getAsJsonArray(key)) {
                if (raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isNumber()) {
                    collector.add(raw.getAsInt());
                }
            }
        }
    }
    private enum ConditionKind {
        STAGE_UNLOCKED,
        STAGE_LOCKED,
        ASCENSION_REWARD_OWNED,
        ASCENSION_OFFER_PENDING,
        CURRENT_DIMENSION,
        CURRENT_BIOME,
        WORLD_DAY_GTE,
        PLAYER_DISTANCE_FROM_SPAWN,
        LOADED_MOD,
        CONFIG_TOGGLE_ENABLED,
        ENTITY_TYPE,
        ENTITY_TAG,
        ENTITY_NOT_BOSS,
        ENTITY_IS_MUTATED,
        PLAYER_COUNT_ONLINE,
        APOTHEOSIS_WORLD_TIER_COMPARE,
        RANDOM_CHANCE,
        MOON_PHASE,
        STRUCTURE_CONTEXT,
        INVASION_ACTIVE,
        INVASION_TAG,
        UNSUPPORTED
    }
    public record CompiledRule(
            Identifier id,
            int priority,
            ExecutionScope executionScope,
            double chance,
            long cooldownMillis,
            List<CompiledCondition> conditions,
            List<CompiledAction> actions,
            List<String> tags) implements WorldAwakenedConflictResolution.Prioritized {
    }
    public record CompiledCondition(
            Identifier typeId,
            ConditionKind kind,
            Optional<Identifier> resourceRef,
            Optional<String> text,
            OptionalDouble value,
            OptionalDouble min,
            OptionalDouble max,
            Set<Integer> intValues) {
    }
    public record CompiledAction(
            Identifier typeId,
            WorldAwakenedRuleActionKind kind,
            Optional<Identifier> resourceRef,
            Optional<String> text,
            Optional<String> operator,
            OptionalDouble value,
            int priority,
            int authoredIndex) {
    }
    private record ConditionFailure(
            WorldAwakenedRejectionReason reason,
            String detail) {
    }
    private record ScopeResolution(
            boolean valid,
            ExecutionScope scope,
            Set<Identifier> stageSnapshot,
            WorldAwakenedRuleStateSnapshot stateSnapshot,
            String stateKey,
            WorldAwakenedRejectionReason rejectionReason,
            String detail) {
    }
}
