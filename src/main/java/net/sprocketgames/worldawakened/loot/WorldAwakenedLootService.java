package net.sprocketgames.worldawakened.loot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionRewardEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.sprocketgames.worldawakened.util.LoadedMods;
import net.sprocketgames.worldawakened.debug.RuntimeMetrics;
import net.sprocketgames.worldawakened.compat.WorldAwakenedCompatibilityService;
import net.sprocketgames.worldawakened.compat.apotheosis.WorldAwakenedApotheosisTierFilter;
import net.sprocketgames.worldawakened.config.WorldAwakenedCommonConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.data.definition.LootProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.LootProfileType;
import net.sprocketgames.worldawakened.data.definition.LootBonusXpDefinition;
import net.sprocketgames.worldawakened.data.definition.LootBonusXpMode;
import net.sprocketgames.worldawakened.data.definition.LootReplaceMode;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDiagnosticCodes;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.invasion.WorldAwakenedInvasionService;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import net.sprocketgames.worldawakened.spawning.selector.WorldAwakenedEntityContextView;

public final class WorldAwakenedLootService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier EVENT_ENTITY_KILLED = id("entity_killed");
    private static final Identifier EVENT_CHEST_GENERATED = id("chest_generated");
    private static final Identifier EVENT_INVASION_COMPLETED = id("invasion_completed");
    private static final Identifier EVENT_DEBUG_EVALUATE = id("debug_loot_evaluate");
    private static final Set<Identifier> LIVE_REWARD_EVENTS = Set.of(
            EVENT_ENTITY_KILLED,
            EVENT_CHEST_GENERATED,
            EVENT_INVASION_COMPLETED);
    private static final Comparator<CompiledLootProfile> PROFILE_ORDER =
            Comparator.comparing(profile -> profile.id().toString());

    private final WorldAwakenedDatapackService datapackService;
    private final WorldAwakenedStageService stageService;
    private final WorldAwakenedInvasionService invasionService;
    private final WorldAwakenedCompatibilityService compatibilityService;
    private final AtomicReference<CachedCompiledLoot> cache =
            new AtomicReference<>(new CachedCompiledLoot(0L, CompiledLootGraph.empty()));
    private final AtomicLong traceCounter = new AtomicLong(0L);

    public WorldAwakenedLootService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService) {
        this(
                datapackService,
                stageService,
                new WorldAwakenedInvasionService(datapackService, stageService),
                new WorldAwakenedCompatibilityService(datapackService));
    }

    public WorldAwakenedLootService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService,
            WorldAwakenedInvasionService invasionService) {
        this(
                datapackService,
                stageService,
                invasionService,
                new WorldAwakenedCompatibilityService(datapackService));
    }

    public WorldAwakenedLootService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService,
            WorldAwakenedInvasionService invasionService,
            WorldAwakenedCompatibilityService compatibilityService) {
        this.datapackService = datapackService;
        this.stageService = stageService;
        this.invasionService = invasionService;
        this.compatibilityService = compatibilityService;
    }

    public List<Identifier> loadedLootProfileIds() {
        return compiledLoot().orderedProfileIds();
    }

    public LootRunResult onEntityKilledDrops(
            ServerLevel level,
            LivingEntity target,
            ServerPlayer killer,
            Collection<ItemEntity> drops) {
        if (!WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedCommonConfig.ENABLE_LOOT_EVOLUTION.get()) {
            return LootRunResult.skipped(
                    nextTraceId(),
                    EVENT_ENTITY_KILLED,
                    LootContextSnapshot.empty(),
                    WorldAwakenedDiagnosticCodes.REWARD_EVENT_UNSUPPORTED,
                    "loot_evolution_disabled");
        }

        LootContextSnapshot context = buildEntityKillContext(level, target, killer, false);
        LootRunResult result = evaluate(context, Optional.empty(), collectDropSummary(drops), false, quality(killer, context));
        if (result.skipped()) {
            return result;
        }

        boolean changed = applyResolvedDrops(level, target, drops, result);
        List<RewardItem> appliedSummary = collectDropSummary(drops);
        return result.withLiveApplied(changed, appliedSummary);
    }

    public int onEntityKilledExperience(
            ServerLevel level,
            LivingEntity target,
            ServerPlayer killer,
            int vanillaExperience) {
        if (!WorldAwakenedFeatureGates.modEnabled()
                || !WorldAwakenedCommonConfig.ENABLE_LOOT_EVOLUTION.get()
                || vanillaExperience <= 0) {
            return vanillaExperience;
        }

        LootContextSnapshot context = buildEntityKillContext(level, target, killer, false);
        int result = vanillaExperience;
        String traceId = nextTraceId();
        for (CompiledLootProfile profile : candidateProfiles(compiledLoot(), context, Optional.empty())) {
            if (profile.bonusXp().isEmpty()
                    || validateProfileAgainstContext(profile, context, false).isPresent()) {
                continue;
            }
            CompiledBonusXp bonus = profile.bonusXp().get();
            if (!bonus.enabled()
                    || deterministicRoll(context, profile.id(), traceId, "bonus_xp_chance", -1) >= bonus.chance()) {
                continue;
            }
            if (bonus.mode() == LootBonusXpMode.MULTIPLIER) {
                result = saturatingExperience(Math.round(result * bonus.multiplier()));
            } else {
                int amount = bonus.minimum();
                if (bonus.maximum() > bonus.minimum()) {
                    double roll = deterministicRoll(context, profile.id(), traceId, "bonus_xp_amount", -1);
                    int span = bonus.maximum() - bonus.minimum() + 1;
                    amount += Math.min(span - 1, (int) Math.floor(roll * span));
                }
                result = saturatingExperience((long) result + amount);
            }
        }
        double boost = invasionBonus(killer, context);
        if (boost > 0 && result > 0) {
            // Preserve fractional gains for low-XP mobs without a guaranteed +1 on each kill.
            double roll = deterministicRoll(context, EVENT_ENTITY_KILLED, traceId, "pressure_xp", -1);
            result = boostedXp(result, boost, roll);
        }
        return result;
    }

    static int boostedXp(int xp, double boost, double roll) {
        if (xp <= 0 || boost <= 0) return xp;
        double extra = xp * Math.min(1, boost);
        return saturatingExperience((long) xp + (long) extra + (roll < extra - Math.floor(extra) ? 1 : 0));
    }

    private static double invasionBonus(ServerPlayer player, LootContextSnapshot context) {
        return player != null && context.invasionActive() && context.targetType() == LootTargetType.ENTITY
                ? WorldAwakenedAscensionRewardEffects.bonus(player, "invasion_reward_bonus") : 0;
    }

    private static double quality(ServerPlayer player, LootContextSnapshot context) {
        if (player == null) return 0;
        return WorldAwakenedAscensionRewardEffects.bonus(player, "loot_quality_bonus") + invasionBonus(player, context);
    }

    static double adjustedChance(double base, double quality, LootReplaceMode mode) {
        if (mode != LootReplaceMode.INJECT && mode != LootReplaceMode.ADD_BONUS_POOL) return base;
        return Math.min(1, base * (1 + clamp(quality, 0, 1)));
    }

    public boolean onChestLootGenerated(LootContext lootContext, List<ItemStack> generatedLoot) {
        if (!WorldAwakenedFeatureGates.modEnabled()
                || !WorldAwakenedCommonConfig.ENABLE_LOOT_EVOLUTION.get()
                || !(lootContext.getLevel() instanceof ServerLevel level)
                || !lootContext.hasParameter(LootContextParams.ORIGIN)) {
            return false;
        }
        Object contextEntity = lootContext.getOptionalParameter(LootContextParams.THIS_ENTITY);
        if (contextEntity != null && !(contextEntity instanceof Player)) {
            return false;
        }
        Identifier tableId = lootContext.getQueriedLootTableId();
        if (tableId == null) {
            return false;
        }
        ServerPlayer player = contextEntity instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        BlockPos origin = BlockPos.containing(lootContext.getParameter(LootContextParams.ORIGIN));
        LootContextSnapshot context = buildChestContext(level, tableId, origin, player);
        List<RewardItem> baseline = collectStackSummary(generatedLoot);
        LootRunResult result = evaluate(context, Optional.empty(), baseline, false, quality(player, context));
        if (result.skipped() || result.operations().isEmpty()) {
            return false;
        }
        return applyResolvedStacks(generatedLoot, result.operations());
    }

    private static int saturatingExperience(long value) {
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, value));
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    public LootRunResult debugEvaluate(
            ServerLevel level,
            LootTargetType targetType,
            Identifier targetId,
            ServerPlayer player) {
        Optional<LootContextSnapshot> context = buildDebugContext(level, targetType, targetId, player);
        if (context.isEmpty()) {
            return LootRunResult.skipped(
                    nextTraceId(),
                    EVENT_DEBUG_EVALUATE,
                    LootContextSnapshot.empty(),
                    WorldAwakenedDiagnosticCodes.DEBUG_LOOT_TARGET_INVALID,
                    "invalid_debug_target");
        }
        return evaluate(context.get(), Optional.empty(), List.of(), true, quality(player, context.get()));
    }

    public LootRunResult debugForceProfile(
            ServerLevel level,
            Identifier profileId,
            LootTargetType targetType,
            Identifier targetId,
            ServerPlayer player) {
        Optional<LootContextSnapshot> context = buildDebugContext(level, targetType, targetId, player);
        if (context.isEmpty()) {
            return LootRunResult.skipped(
                    nextTraceId(),
                    EVENT_DEBUG_EVALUATE,
                    LootContextSnapshot.empty(),
                    WorldAwakenedDiagnosticCodes.DEBUG_LOOT_TARGET_INVALID,
                    "invalid_debug_target");
        }
        return evaluate(context.get(), Optional.of(profileId), List.of(), true, quality(player, context.get()));
    }

    LootRunResult evaluateDebugContext(
            LootContextSnapshot context,
            Optional<Identifier> forcedProfileId,
            List<RewardItem> baselineDrops) {
        return evaluate(context, forcedProfileId, baselineDrops, true, 0);
    }

    private LootRunResult evaluate(
            LootContextSnapshot context,
            Optional<Identifier> forcedProfileId,
            List<RewardItem> baselineDrops,
            boolean debugContext, double quality) {
        long start = System.nanoTime();
        try {
            return evaluateProfiles(context, forcedProfileId, baselineDrops, debugContext, quality);
        } finally {
            RuntimeMetrics.LOOT.record(start);
        }
    }

    private LootRunResult evaluateProfiles(LootContextSnapshot context, Optional<Identifier> forcedProfileId,
            List<RewardItem> baselineDrops, boolean debugContext, double quality) {
        String traceId = nextTraceId();
        CompiledLootGraph compiled = compiledLoot();

        if (!debugContext && !LIVE_REWARD_EVENTS.contains(context.sourceEventId())) {
            return LootRunResult.skipped(
                    traceId,
                    context.sourceEventId(),
                    context,
                    WorldAwakenedDiagnosticCodes.REWARD_EVENT_UNSUPPORTED,
                    "unsupported_reward_event:" + context.sourceEventId());
        }

        List<CompiledLootProfile> candidates = candidateProfiles(compiled, context, forcedProfileId);
        if (forcedProfileId.isPresent() && candidates.isEmpty()) {
            return LootRunResult.skipped(
                    traceId,
                    context.sourceEventId(),
                    context,
                    WorldAwakenedDiagnosticCodes.DEBUG_LOOT_PROFILE_NOT_FOUND,
                    "forced_profile_not_found:" + forcedProfileId.get());
        }

        List<Identifier> candidateIds = candidates.stream()
                .map(CompiledLootProfile::id)
                .toList();

        boolean sensitiveTarget = context.lootTableId().isPresent()
                && isApotheosisSensitiveTarget(compiled, context.lootTableId().get());
        List<ProfileDecision> decisions = new ArrayList<>();
        List<ResolvedOperation> resolvedOperations = new ArrayList<>();
        Set<Identifier> seenProfiles = new LinkedHashSet<>();

        for (CompiledLootProfile profile : candidates) {
            if (!seenProfiles.add(profile.id())) {
                decisions.add(ProfileDecision.rejected(
                        profile.id(),
                        "duplicate_blocked",
                        "same profile selected more than once in one resolver pass",
                        WorldAwakenedDiagnosticCodes.REWARD_CONTRIBUTOR_DUPLICATE_BLOCKED,
                        profile.replaceMode(),
                        profile.replaceMode(),
                        sensitiveTarget,
                        "blocked_duplicate"));
                continue;
            }

            Optional<ProfileDecision> hardRejection = validateProfileAgainstContext(profile, context, sensitiveTarget);
            if (hardRejection.isPresent()) {
                decisions.add(hardRejection.get());
                continue;
            }

            ModeResolution modeResolution = resolveMode(profile.replaceMode(), context, sensitiveTarget);
            if (modeResolution.blocked()) {
                decisions.add(ProfileDecision.rejected(
                        profile.id(),
                        "policy_blocked",
                        modeResolution.detail(),
                        modeResolution.diagnosticCode(),
                        profile.replaceMode(),
                        modeResolution.resolvedMode(),
                        sensitiveTarget,
                        modeResolution.fallbackAction()));
                continue;
            }

            if (profile.entries().isEmpty()) {
                continue;
            }
            // Rolls are in [0, 1), so zero means "never" and one means "always".
            double effectiveChance = adjustedChance(profile.itemChance(), quality, modeResolution.resolvedMode());
            if (deterministicRoll(context, profile.id(), traceId, "item_chance", -1) >= effectiveChance) {
                decisions.add(ProfileDecision.rejected(
                        profile.id(),
                        "item_chance_missed",
                        "independent item reward chance did not pass (" + effectiveChance + ")",
                        "",
                        profile.replaceMode(),
                        modeResolution.resolvedMode(),
                        sensitiveTarget,
                        modeResolution.fallbackAction()));
                continue;
            }

            Optional<RewardItem> selected = selectReward(profile, context, traceId);
            if (selected.isEmpty()) {
                decisions.add(ProfileDecision.rejected(
                        profile.id(),
                        "entry_invalid",
                        "no valid weighted loot entry could be selected",
                        WorldAwakenedDiagnosticCodes.INVALID_REFERENCE,
                        profile.replaceMode(),
                        modeResolution.resolvedMode(),
                        sensitiveTarget,
                        modeResolution.fallbackAction()));
                continue;
            }

            decisions.add(ProfileDecision.matched(
                    profile.id(),
                    modeResolution.resolvedMode(),
                    profile.replaceMode(),
                    selected.get(),
                    sensitiveTarget,
                    modeResolution.fallbackAction(),
                    modeResolution.diagnosticCode(),
                    modeResolution.detail()));
            resolvedOperations.add(new ResolvedOperation(
                    profile.id(),
                    modeResolution.resolvedMode(),
                    selected.get(),
                    modeResolution.fallbackAction()));
        }

        resolvedOperations.sort(Comparator.comparing(operation -> operation.profileId().toString()));
        List<RewardItem> finalOutcome = simulateOutcome(baselineDrops, resolvedOperations);

        if (WorldAwakenedFeatureGates.debugLoggingEnabled()) {
            WorldAwakenedLog.debug(
                    LOGGER,
                    WorldAwakenedLogCategory.PIPELINE,
                    "trace={} event={} target_type={} target_id={} candidates={} matched={} final_items={}",
                    traceId,
                    context.sourceEventId(),
                    context.targetType().serialized(),
                    context.targetId(),
                    candidateIds.size(),
                    decisions.stream().filter(ProfileDecision::matched).count(),
                    formatRewardItems(finalOutcome));
        }

        return new LootRunResult(
                traceId,
                context.sourceEventId(),
                context,
                candidateIds,
                List.copyOf(decisions),
                List.copyOf(resolvedOperations),
                List.copyOf(finalOutcome),
                true,
                false,
                false,
                "",
                "");
    }

    private Optional<ProfileDecision> validateProfileAgainstContext(
            CompiledLootProfile profile,
            LootContextSnapshot context,
            boolean sensitiveTarget) {
        if (!profile.appliesTo(context.targetType())) {
            return Optional.of(ProfileDecision.rejected(
                    profile.id(),
                    "profile_type_mismatch",
                    "profile type does not apply to this loot context",
                    WorldAwakenedDiagnosticCodes.REWARD_CONTEXT_MISSING,
                    profile.replaceMode(),
                    profile.replaceMode(),
                    sensitiveTarget,
                    "context_rejected"));
        }
        if (context.targetType() == LootTargetType.ENTITY && !profile.targetEntities().isEmpty()
                && (context.entityTypeId().isEmpty() || !profile.targetEntities().contains(context.entityTypeId().get()))) {
            return Optional.of(ProfileDecision.rejected(
                    profile.id(), "entity_target_failed", "mob is not in this profile's explicit target list",
                    WorldAwakenedDiagnosticCodes.SELECTOR_INVALID, profile.replaceMode(), profile.replaceMode(),
                    sensitiveTarget, "target_rejected"));
        }
        if (!profile.eligibleDimensions().isEmpty()
                && !profile.eligibleDimensions().contains(context.dimensionId())) {
            return Optional.of(ProfileDecision.rejected(
                    profile.id(), "dimension_target_failed", "current dimension is not in this profile's selected dimensions",
                    WorldAwakenedDiagnosticCodes.SELECTOR_INVALID, profile.replaceMode(), profile.replaceMode(),
                    sensitiveTarget, "target_rejected"));
        }
        if (!profile.mutationRarityFilter().matches(context.mutationRarity())) {
            return Optional.of(ProfileDecision.rejected(
                    profile.id(), "mutation_rarity_filter_failed", "mob rarity did not match this profile's filter",
                    WorldAwakenedDiagnosticCodes.SELECTOR_INVALID, profile.replaceMode(), profile.replaceMode(),
                    sensitiveTarget, "rarity_filter_rejected"));
        }
        if (profile.configGate().isPresent()) {
            String gate = profile.configGate().get();
            if (!context.configToggles().getOrDefault(gate, false)) {
                return Optional.of(ProfileDecision.rejected(
                        profile.id(),
                        "config_gate_failed",
                        "config gate disabled: " + gate,
                        WorldAwakenedDiagnosticCodes.CONFIG_GATE_INVALID,
                        profile.replaceMode(),
                        profile.replaceMode(),
                        sensitiveTarget,
                        "config_gate_disabled"));
            }
        }

        if (!profile.stageFilter().matches(activeStageSnapshot(context), stageService.stageRegistry())) {
            return Optional.of(ProfileDecision.rejected(
                    profile.id(),
                    "stage_filter_failed",
                    "stage_filters rejected current context",
                    WorldAwakenedDiagnosticCodes.INVALID_REFERENCE,
                    profile.replaceMode(),
                    profile.replaceMode(),
                    sensitiveTarget,
                    "stage_filter_rejected"));
        }

        if (profile.apotheosisTierFilter().isPresent()) {
            if (context.apotheosisWorldTier().isEmpty()) {
                return Optional.of(ProfileDecision.rejected(
                        profile.id(),
                        "apotheosis_filter_unavailable",
                        context.apotheosisTierDetail().orElse("apotheosis_tier_provider_unavailable"),
                        WorldAwakenedDiagnosticCodes.INTEGRATION_INACTIVE,
                        profile.replaceMode(),
                        profile.replaceMode(),
                        sensitiveTarget,
                        "fail_closed"));
            }
            if (!profile.apotheosisTierFilter().get().matches(context.apotheosisWorldTier().getAsDouble())) {
                return Optional.of(ProfileDecision.rejected(
                        profile.id(),
                        "apotheosis_filter_failed",
                        "apotheosis_tier_filters rejected current tier context",
                        WorldAwakenedDiagnosticCodes.SELECTOR_INVALID,
                        profile.replaceMode(),
                        profile.replaceMode(),
                        sensitiveTarget,
                        "tier_filter_rejected"));
            }
        }

        for (CompiledCondition condition : profile.conditions()) {
            if (!conditionMatches(condition, context, profile.id(), "conditions")) {
                return Optional.of(ProfileDecision.rejected(
                        profile.id(),
                        "condition_failed",
                        "condition failed: " + condition.typeId(),
                        WorldAwakenedDiagnosticCodes.REWARD_CONTEXT_MISSING,
                        profile.replaceMode(),
                        profile.replaceMode(),
                        sensitiveTarget,
                        "condition_failed"));
            }
        }

        for (CompiledCondition condition : profile.modConditions()) {
            if (!conditionMatches(condition, context, profile.id(), "mod_conditions")) {
                return Optional.of(ProfileDecision.rejected(
                        profile.id(),
                        "mod_condition_failed",
                        "mod condition failed: " + condition.typeId(),
                        WorldAwakenedDiagnosticCodes.REWARD_CONTEXT_MISSING,
                        profile.replaceMode(),
                        profile.replaceMode(),
                        sensitiveTarget,
                        "mod_condition_failed"));
            }
        }

        return Optional.empty();
    }

    private ModeResolution resolveMode(
            LootReplaceMode requestedMode,
            LootContextSnapshot context,
            boolean sensitiveTarget) {
        boolean destructiveMode = requestedMode == LootReplaceMode.REMOVE_ENTRIES
                || requestedMode == LootReplaceMode.REPLACE_ENTRIES;
        if (!destructiveMode) {
            return ModeResolution.allowed(requestedMode, "", "", "none");
        }

        if (WorldAwakenedCommonConfig.INJECT_ONLY.get() || !WorldAwakenedCommonConfig.ALLOW_ENTRY_REPLACEMENT.get()) {
            return ModeResolution.blocked(
                    requestedMode,
                    WorldAwakenedDiagnosticCodes.REWARD_POLICY_DESTRUCTIVE_MODE_BLOCKED,
                    "destructive loot mode is disabled by loot.inject_only or loot.allow_entry_replacement policy",
                    "blocked");
        }

        if (!context.apotheosisCompatActive() || !sensitiveTarget) {
            return ModeResolution.allowed(requestedMode, "", "", "none");
        }

        String policy = WorldAwakenedCommonConfig.APOTHEOSIS_LOOT_UNSAFE_MODE_POLICY.get()
                .trim()
                .toLowerCase(Locale.ROOT);
        return switch (policy) {
            case "downgrade_additive", "downgrade" -> ModeResolution.allowed(
                    LootReplaceMode.INJECT,
                    WorldAwakenedDiagnosticCodes.APOTHEOSIS_LOOT_MODE_UNSAFE,
                    "unsafe destructive mode downgraded to inject on Apotheosis-sensitive target",
                    "downgraded_to_inject");
            case "disable_profile_branch", "disable" -> ModeResolution.blocked(
                    requestedMode,
                    WorldAwakenedDiagnosticCodes.APOTHEOSIS_LOOT_OVERRIDE_BLOCKED,
                    "unsafe destructive mode disabled on Apotheosis-sensitive target",
                    "disabled_branch");
            case "block" -> ModeResolution.blocked(
                    requestedMode,
                    WorldAwakenedDiagnosticCodes.APOTHEOSIS_LOOT_OVERRIDE_BLOCKED,
                    "unsafe destructive mode blocked on Apotheosis-sensitive target",
                    "blocked");
            default -> ModeResolution.blocked(
                    requestedMode,
                    WorldAwakenedDiagnosticCodes.APOTHEOSIS_LOOT_OVERRIDE_BLOCKED,
                    "unknown loot_unsafe_mode_policy value blocked destructive mode on Apotheosis-sensitive target",
                    "blocked");
        };
    }

    private static List<RewardItem> simulateOutcome(
            List<RewardItem> baselineDrops,
            List<ResolvedOperation> operations) {
        List<RewardItem> working = new ArrayList<>(baselineDrops);
        List<ResolvedOperation> replacements = operations.stream()
                .filter(operation -> operation.mode() == LootReplaceMode.REPLACE_ENTRIES)
                .toList();
        List<ResolvedOperation> removals = operations.stream()
                .filter(operation -> operation.mode() == LootReplaceMode.REMOVE_ENTRIES)
                .toList();
        List<ResolvedOperation> injects = operations.stream()
                .filter(operation -> operation.mode() == LootReplaceMode.INJECT
                        || operation.mode() == LootReplaceMode.ADD_BONUS_POOL)
                .toList();

        if (!replacements.isEmpty()) {
            working.clear();
            for (ResolvedOperation operation : replacements) {
                working.add(operation.selectedReward());
            }
        }

        if (!removals.isEmpty()) {
            Set<Identifier> removeIds = removals.stream()
                    .map(operation -> operation.selectedReward().itemId())
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
            working = new ArrayList<>(working.stream()
                    .filter(item -> !removeIds.contains(item.itemId()))
                    .toList());
        }

        for (ResolvedOperation inject : injects) {
            working.add(inject.selectedReward());
        }
        return List.copyOf(working);
    }

    private static boolean applyResolvedDrops(
            ServerLevel level,
            LivingEntity target,
            Collection<ItemEntity> drops,
            LootRunResult result) {
        List<ResolvedOperation> replacements = result.operations().stream()
                .filter(operation -> operation.mode() == LootReplaceMode.REPLACE_ENTRIES)
                .toList();
        List<ResolvedOperation> removals = result.operations().stream()
                .filter(operation -> operation.mode() == LootReplaceMode.REMOVE_ENTRIES)
                .toList();
        List<ResolvedOperation> injects = result.operations().stream()
                .filter(operation -> operation.mode() == LootReplaceMode.INJECT
                        || operation.mode() == LootReplaceMode.ADD_BONUS_POOL)
                .toList();

        boolean changed = false;
        if (!replacements.isEmpty()) {
            drops.clear();
            changed = true;
            for (ResolvedOperation replacement : replacements) {
                spawnDrop(level, target, drops, replacement.selectedReward());
            }
        }

        if (!removals.isEmpty()) {
            Set<Identifier> removeIds = removals.stream()
                    .map(operation -> operation.selectedReward().itemId())
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
            if (!removeIds.isEmpty()) {
                boolean removed = drops.removeIf(drop -> removeIds.contains(BuiltInRegistries.ITEM.getKey(drop.getItem().getItem())));
                changed = changed || removed;
            }
        }

        if (!injects.isEmpty()) {
            for (ResolvedOperation inject : injects) {
                if (spawnDrop(level, target, drops, inject.selectedReward())) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean spawnDrop(
            ServerLevel level,
            LivingEntity target,
            Collection<ItemEntity> drops,
            RewardItem reward) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(reward.itemId());
        if (item.isEmpty() || reward.count() <= 0) {
            return false;
        }
        ItemStack stack = new ItemStack(item.get(), reward.count());
        ItemEntity entity = new ItemEntity(level, target.getX(), target.getY(), target.getZ(), stack);
        return drops.add(entity);
    }

    private static List<RewardItem> collectDropSummary(Collection<ItemEntity> drops) {
        List<RewardItem> summary = new ArrayList<>();
        for (ItemEntity drop : drops) {
            ItemStack stack = drop.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            summary.add(new RewardItem(itemId, stack.getCount()));
        }
        return List.copyOf(summary);
    }

    private static List<RewardItem> collectStackSummary(Collection<ItemStack> stacks) {
        List<RewardItem> summary = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                summary.add(new RewardItem(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount()));
            }
        }
        return List.copyOf(summary);
    }

    private static boolean applyResolvedStacks(List<ItemStack> stacks, List<ResolvedOperation> operations) {
        boolean changed = false;
        List<ResolvedOperation> replacements = operations.stream()
                .filter(operation -> operation.mode() == LootReplaceMode.REPLACE_ENTRIES)
                .toList();
        if (!replacements.isEmpty()) {
            stacks.clear();
            changed = true;
            for (ResolvedOperation replacement : replacements) {
                changed |= addRewardStack(stacks, replacement.selectedReward());
            }
        }
        Set<Identifier> removals = operations.stream()
                .filter(operation -> operation.mode() == LootReplaceMode.REMOVE_ENTRIES)
                .map(operation -> operation.selectedReward().itemId())
                .collect(java.util.stream.Collectors.toSet());
        if (!removals.isEmpty()) {
            changed |= stacks.removeIf(stack -> removals.contains(BuiltInRegistries.ITEM.getKey(stack.getItem())));
        }
        for (ResolvedOperation operation : operations) {
            if (operation.mode() == LootReplaceMode.INJECT || operation.mode() == LootReplaceMode.ADD_BONUS_POOL) {
                changed |= addRewardStack(stacks, operation.selectedReward());
            }
        }
        return changed;
    }

    private static boolean addRewardStack(List<ItemStack> stacks, RewardItem reward) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(reward.itemId());
        if (item.isEmpty() || reward.count() <= 0) {
            return false;
        }
        stacks.add(new ItemStack(item.get(), reward.count()));
        return true;
    }

    private Optional<RewardItem> selectReward(
            CompiledLootProfile profile,
            LootContextSnapshot context,
            String traceId) {
        if (profile.entries().isEmpty()) {
            return Optional.empty();
        }
        int totalWeight = profile.entries().stream()
                .mapToInt(CompiledLootEntry::weight)
                .filter(weight -> weight > 0)
                .sum();
        if (totalWeight <= 0) {
            return Optional.empty();
        }

        double selectionRoll = deterministicRoll(context, profile.id(), traceId, "entry_select", -1);
        int threshold = Math.min(totalWeight - 1, (int) Math.floor(selectionRoll * totalWeight));
        int cursor = 0;
        CompiledLootEntry selected = null;
        for (CompiledLootEntry entry : profile.entries()) {
            if (entry.weight() <= 0) {
                continue;
            }
            cursor += entry.weight();
            if (threshold < cursor) {
                selected = entry;
                break;
            }
        }
        if (selected == null) {
            selected = profile.entries().get(0);
        }

        int count = selected.minCount();
        if (selected.maxCount() > selected.minCount()) {
            double countRoll = deterministicRoll(context, profile.id(), traceId, "entry_count", selected.authoredIndex());
            int span = selected.maxCount() - selected.minCount() + 1;
            count = selected.minCount() + Math.min(span - 1, (int) Math.floor(countRoll * span));
        }
        if (count <= 0) {
            return Optional.empty();
        }
        return Optional.of(new RewardItem(selected.itemId(), count));
    }

    private static boolean conditionMatches(
            CompiledCondition condition,
            LootContextSnapshot context,
            Identifier ownerId,
            String channelSuffix) {
        return switch (condition.kind()) {
            case STAGE_UNLOCKED -> condition.resourceRef()
                    .map(stage -> containsStage(activeStageSnapshot(context), context.stageRegistry(), stage))
                    .orElse(false);
            case STAGE_LOCKED -> condition.resourceRef()
                    .map(stage -> !containsStage(activeStageSnapshot(context), context.stageRegistry(), stage))
                    .orElse(false);
            case CURRENT_DIMENSION -> condition.resourceRef()
                    .map(context.dimensionId()::equals)
                    .orElse(false);
            case CURRENT_BIOME -> condition.resourceRef()
                    .map(biome -> context.biomeId().map(biome::equals).orElse(false))
                    .orElse(false);
            case WORLD_DAY_GTE -> condition.value().isPresent()
                    && context.worldDay().isPresent()
                    && context.worldDay().getAsLong() >= (long) condition.value().getAsDouble();
            case ENTITY_TYPE -> condition.resourceRef()
                    .map(entity -> context.entityTypeId().map(entity::equals).orElse(false))
                    .orElse(false);
            case ENTITY_TAG -> condition.tagMatcher()
                    .map(matcher -> matcher.matches(context.entityTags()))
                    .orElse(false);
            case ENTITY_NOT_BOSS -> context.entityTypeId().isPresent() && !context.entityIsBoss();
            case ENTITY_IS_MUTATED -> context.entityIsMutated();
            case LOADED_MOD -> condition.text()
                    .map(modId -> context.loadedMods().contains(modId.toLowerCase(Locale.ROOT)))
                    .orElse(false);
            case CONFIG_TOGGLE_ENABLED -> condition.text()
                    .map(toggle -> context.configToggles().getOrDefault(toggle, false))
                    .orElse(false);
            case RANDOM_CHANCE -> {
                double chance = condition.value().orElse(1.0D);
                double roll = deterministicRoll(
                        context,
                        ownerId,
                        context.traceSeed(),
                        "condition_random_chance:" + channelSuffix,
                        condition.conditionIndex());
                yield roll <= chance;
            }
            case MOON_PHASE -> context.worldDay().isPresent()
                    && condition.intValues().contains((int) Math.floorMod(context.worldDay().getAsLong(), 8L));
            case STRUCTURE_CONTEXT -> {
                if (condition.text().isEmpty()) {
                    yield context.structureContext().isPresent();
                }
                yield context.structureContext().map(value -> value.equals(condition.text().get())).orElse(false);
            }
            case INVASION_ACTIVE -> {
                if (!context.invasionActive()) {
                    yield false;
                }
                if (condition.resourceRef().isEmpty()) {
                    yield true;
                }
                yield context.invasionProfileId().map(condition.resourceRef().get()::equals).orElse(false);
            }
            case INVASION_TAG -> condition.text()
                    .map(context.invasionTags()::contains)
                    .orElse(false);
            case LOOT_TABLE -> condition.resourceRef()
                    .map(table -> context.lootTableId().map(table::equals).orElse(false))
                    .orElse(false);
            case EVENT_TYPE -> condition.text()
                    .map(expected -> expected.equals(context.sourceEventId().toString()))
                    .orElse(false);
            case UNSUPPORTED -> false;
        };
    }

    private List<CompiledLootProfile> candidateProfiles(
            CompiledLootGraph compiled,
            LootContextSnapshot context,
            Optional<Identifier> forcedProfileId) {
        if (forcedProfileId.isPresent()) {
            CompiledLootProfile forced = compiled.profilesById().get(forcedProfileId.get());
            return forced == null ? List.of() : List.of(forced);
        }
        LinkedHashSet<CompiledLootProfile> candidates = new LinkedHashSet<>();
        if (context.targetType() == LootTargetType.ENTITY && context.entityTypeId().isPresent()) {
            candidates.addAll(compiled.profilesByTargetEntity()
                    .getOrDefault(context.entityTypeId().get(), List.of()));
        }
        if (context.lootTableId().isPresent()) {
            candidates.addAll(compiled.profilesByTargetLootTable()
                    .getOrDefault(context.lootTableId().get(), List.of()));
        }
        return candidates.stream().sorted(PROFILE_ORDER).toList();
    }

    private LootContextSnapshot buildEntityKillContext(
            ServerLevel level,
            LivingEntity target,
            ServerPlayer killer,
            boolean debug) {
        Identifier entityTypeId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        Optional<Identifier> biomeId = resolveBiome(level, target.blockPosition());
        Set<Identifier> entityTags = collectEntityTags(target.getType());
        boolean entityIsBoss = datapackService.currentSnapshot()
                .data()
                .bossClassifier()
                .isBoss(new EntityContext(entityTypeId, entityTags, mobCategory(target)));
        WorldAwakenedMutationProvenance.MutationProvenanceView provenance =
                WorldAwakenedMutationProvenance.read(target.getPersistentData());
        Set<Identifier> mutationTags = new LinkedHashSet<>(provenance.mutationIds());
        Set<Identifier> worldStages = stageService.getActiveStages(level);
        Set<Identifier> playerStages = killer == null ? Set.of() : stageService.getActiveStages(level, killer);
        Optional<Identifier> lootTableId = target.getLootTable().map(key -> key.identifier());
        Map<String, Boolean> toggles = configToggles();
        WorldAwakenedInvasionService.InvasionContextSnapshot invasionContext = invasionService.gameplayContext(level, killer);
        WorldAwakenedCompatibilityService.ApotheosisTierResolution apotheosisTier =
                compatibilityService.resolveApotheosisWorldTier(
                        level,
                        killer,
                        WorldAwakenedCompatibilityService.ApotheosisTierUseCase.LOOT_SCALING);

        return new LootContextSnapshot(
                debug ? EVENT_DEBUG_EVALUATE : EVENT_ENTITY_KILLED,
                LootTargetType.ENTITY,
                entityTypeId,
                lootTableId,
                Optional.of(entityTypeId),
                entityTags,
                entityIsBoss,
                provenance.hasProvenance(),
                Set.copyOf(mutationTags),
                provenance.rarityId(),
                killer == null ? Optional.empty() : Optional.of(killer.getUUID().toString()),
                killer == null ? Optional.empty() : Optional.of(killer.getGameProfile().name()),
                level.dimension().identifier(),
                biomeId,
                Optional.empty(),
                OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                Set.copyOf(worldStages),
                Set.copyOf(playerStages),
                stageService.stageRegistry(),
                invasionContext.invasionActive(),
                invasionContext.profileId(),
                invasionContext.tags(),
                compatibilityService.apotheosisCompatActive(),
                apotheosisTier.tierValue(),
                apotheosisTier.available()
                        ? Optional.empty()
                        : Optional.of(apotheosisTier.detail()),
                LoadedMods.IDS,
                toggles,
                Long.toUnsignedString(level.getGameTime()),
                debug);
    }

    private LootContextSnapshot buildChestContext(
            ServerLevel level,
            Identifier lootTableId,
            BlockPos origin,
            ServerPlayer player) {
        Set<Identifier> worldStages = stageService.getActiveStages(level);
        Set<Identifier> playerStages = player == null ? Set.of() : stageService.getActiveStages(level, player);
        WorldAwakenedCompatibilityService.ApotheosisTierResolution apotheosisTier =
                compatibilityService.resolveApotheosisWorldTier(
                        level,
                        player,
                        WorldAwakenedCompatibilityService.ApotheosisTierUseCase.LOOT_SCALING);
        return new LootContextSnapshot(
                EVENT_CHEST_GENERATED,
                LootTargetType.CHEST,
                lootTableId,
                Optional.of(lootTableId),
                Optional.empty(),
                Set.of(),
                false,
                false,
                Set.of(),
                Optional.empty(),
                player == null ? Optional.empty() : Optional.of(player.getUUID().toString()),
                player == null ? Optional.empty() : Optional.of(player.getGameProfile().name()),
                level.dimension().identifier(),
                resolveBiome(level, origin),
                Optional.empty(),
                OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                Set.copyOf(worldStages),
                Set.copyOf(playerStages),
                stageService.stageRegistry(),
                false,
                Optional.empty(),
                Set.of(),
                compatibilityService.apotheosisCompatActive(),
                apotheosisTier.tierValue(),
                apotheosisTier.available() ? Optional.empty() : Optional.of(apotheosisTier.detail()),
                LoadedMods.IDS,
                configToggles(),
                lootTableId + ":" + origin.asLong() + ":" + level.getGameTime(),
                false);
    }

    private Optional<LootContextSnapshot> buildDebugContext(
            ServerLevel level,
            LootTargetType targetType,
            Identifier targetId,
            ServerPlayer player) {
        Set<Identifier> worldStages = stageService.getActiveStages(level);
        Set<Identifier> playerStages = player == null ? Set.of() : stageService.getActiveStages(level, player);
        Optional<Identifier> playerBiomeId = player == null
                ? Optional.empty()
                : resolveBiome(level, player.blockPosition());
        Map<String, Boolean> toggles = configToggles();
        Identifier eventType = targetType == LootTargetType.INVASION_REWARD
                ? EVENT_INVASION_COMPLETED
                : EVENT_DEBUG_EVALUATE;
        WorldAwakenedCompatibilityService.ApotheosisTierResolution apotheosisTier =
                compatibilityService.resolveApotheosisWorldTier(
                        level,
                        player,
                        WorldAwakenedCompatibilityService.ApotheosisTierUseCase.LOOT_SCALING);

        return switch (targetType) {
            case ENTITY -> {
                if (!BuiltInRegistries.ENTITY_TYPE.containsKey(targetId)) {
                    yield Optional.empty();
                }
                EntityType<?> entityType = BuiltInRegistries.ENTITY_TYPE.getValue(targetId);
                Set<Identifier> entityTags = collectEntityTags(entityType);
                boolean isBoss = datapackService.currentSnapshot()
                        .data()
                        .bossClassifier()
                        .isBoss(new EntityContext(targetId, entityTags, "debug"));
                Optional<Identifier> lootTable = Optional.empty();
                try {
                    lootTable = entityType.getDefaultLootTable().map(key -> key.identifier());
                } catch (Exception ignored) {
                }
                var invasion = invasionService.gameplayContext(level, player);
                yield Optional.of(new LootContextSnapshot(
                        eventType,
                        targetType,
                        targetId,
                        lootTable,
                        Optional.of(targetId),
                        entityTags,
                        isBoss,
                        false,
                        Set.of(),
                        Optional.empty(),
                        player == null ? Optional.empty() : Optional.of(player.getUUID().toString()),
                        player == null ? Optional.empty() : Optional.of(player.getGameProfile().name()),
                        level.dimension().identifier(),
                        playerBiomeId,
                        Optional.empty(),
                        OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                        Set.copyOf(worldStages),
                        Set.copyOf(playerStages),
                        stageService.stageRegistry(),
                        invasion.invasionActive(),
                        invasion.profileId(),
                        invasion.tags(),
                        compatibilityService.apotheosisCompatActive(),
                        apotheosisTier.tierValue(),
                        apotheosisTier.available()
                                ? Optional.empty()
                                : Optional.of(apotheosisTier.detail()),
                        LoadedMods.IDS,
                        toggles,
                        "debug:" + level.getGameTime(),
                        true));
            }
            case LOOT_TABLE, CHEST, STRUCTURE -> Optional.of(new LootContextSnapshot(
                    eventType,
                    targetType,
                    targetId,
                    Optional.of(targetId),
                    Optional.empty(),
                    Set.of(),
                    false,
                    false,
                    Set.of(),
                    Optional.empty(),
                    player == null ? Optional.empty() : Optional.of(player.getUUID().toString()),
                    player == null ? Optional.empty() : Optional.of(player.getGameProfile().name()),
                    level.dimension().identifier(),
                    playerBiomeId,
                    targetType == LootTargetType.STRUCTURE ? Optional.of(targetId.toString()) : Optional.empty(),
                    OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                    Set.copyOf(worldStages),
                    Set.copyOf(playerStages),
                    stageService.stageRegistry(),
                    false,
                    Optional.empty(),
                    Set.of(),
                    compatibilityService.apotheosisCompatActive(),
                    apotheosisTier.tierValue(),
                    apotheosisTier.available()
                            ? Optional.empty()
                            : Optional.of(apotheosisTier.detail()),
                    LoadedMods.IDS,
                    toggles,
                    "debug:" + level.getGameTime(),
                    true));
            case INVASION_REWARD -> Optional.of(new LootContextSnapshot(
                    eventType,
                    targetType,
                    targetId,
                    Optional.of(targetId),
                    Optional.empty(),
                    Set.of(),
                    false,
                    false,
                    Set.of(),
                    Optional.empty(),
                    player == null ? Optional.empty() : Optional.of(player.getUUID().toString()),
                    player == null ? Optional.empty() : Optional.of(player.getGameProfile().name()),
                    level.dimension().identifier(),
                    playerBiomeId,
                    Optional.empty(),
                    OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                    Set.copyOf(worldStages),
                    Set.copyOf(playerStages),
                    stageService.stageRegistry(),
                    true,
                    Optional.of(targetId),
                    datapackService.currentSnapshot().data().invasionProfiles().get(targetId) == null
                            ? Set.of()
                            : datapackService.currentSnapshot().data().invasionProfiles().get(targetId).tags().stream()
                                    .map(tag -> tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT))
                                    .filter(tag -> !tag.isBlank())
                                    .collect(java.util.stream.Collectors.toUnmodifiableSet()),
                    compatibilityService.apotheosisCompatActive(),
                    apotheosisTier.tierValue(),
                    apotheosisTier.available()
                            ? Optional.empty()
                            : Optional.of(apotheosisTier.detail()),
                    LoadedMods.IDS,
                    toggles,
                    "debug:" + level.getGameTime(),
                    true));
        };
    }

    private static String mobCategory(LivingEntity entity) {
        return entity.getType().getCategory().getName();
    }

    private static Optional<Identifier> resolveBiome(ServerLevel level, BlockPos position) {
        return level.getBiome(position)
                .unwrapKey()
                .map(ResourceKey::identifier);
    }

    private static Set<Identifier> collectEntityTags(EntityType<?> entityType) {
        LinkedHashSet<Identifier> tags = new LinkedHashSet<>();
        entityType.builtInRegistryHolder().tags().forEach(tag -> tags.add(tag.location()));
        return Set.copyOf(tags);
    }

    private CompiledLootGraph compiledLoot() {
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        CachedCompiledLoot cached = cache.get();
        if (cached.generation() == snapshot.generation()) {
            return cached.graph();
        }

        CompiledLootGraph compiled = compileGraph(snapshot);
        cache.set(new CachedCompiledLoot(snapshot.generation(), compiled));
        return compiled;
    }

    private CompiledLootGraph compileGraph(WorldAwakenedDatapackSnapshot snapshot) {
        List<LootProfileDefinition> definitions = snapshot.data().lootProfiles().values().stream()
                .sorted(Comparator.comparing(definition -> definition.id().toString()))
                .toList();
        Map<Identifier, CompiledLootProfile> byId = new LinkedHashMap<>();
        Map<Identifier, List<CompiledLootProfile>> byTarget = new LinkedHashMap<>();
        Map<Identifier, List<CompiledLootProfile>> byEntity = new LinkedHashMap<>();

        for (LootProfileDefinition definition : definitions) {
            if (!definition.enabled()) {
                continue;
            }
            CompiledLootProfile profile = compileProfile(definition, snapshot.data().rarities());
            boolean hasReward = !profile.entries().isEmpty() || profile.bonusXp().isPresent();
            boolean hasTarget = !profile.targetLootTables().isEmpty() || !profile.targetEntities().isEmpty();
            if (!hasReward || !hasTarget) {
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.VALIDATION,
                        "Loot profile {} compiled with no valid entries or targets and will be ignored",
                        definition.id());
                continue;
            }
            byId.put(profile.id(), profile);
            for (Identifier target : profile.targetLootTables()) {
                byTarget.computeIfAbsent(target, ignored -> new ArrayList<>()).add(profile);
            }
            for (Identifier entity : profile.targetEntities()) {
                byEntity.computeIfAbsent(entity, ignored -> new ArrayList<>()).add(profile);
            }
        }

        for (List<CompiledLootProfile> profiles : byTarget.values()) {
            profiles.sort(PROFILE_ORDER);
        }
        for (List<CompiledLootProfile> profiles : byEntity.values()) {
            profiles.sort(PROFILE_ORDER);
        }

        Set<Identifier> apotheosisSensitiveTargets = compatibilityService.apotheosisSensitiveLootTargets();
        return new CompiledLootGraph(
                Map.copyOf(byId),
                freezeTargetIndex(byTarget),
                freezeTargetIndex(byEntity),
                List.copyOf(byId.keySet()),
                Set.copyOf(apotheosisSensitiveTargets));
    }

    private static Map<Identifier, List<CompiledLootProfile>> freezeTargetIndex(
            Map<Identifier, List<CompiledLootProfile>> byTarget) {
        Map<Identifier, List<CompiledLootProfile>> frozen = new LinkedHashMap<>();
        for (Map.Entry<Identifier, List<CompiledLootProfile>> entry : byTarget.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Map.copyOf(frozen);
    }

    private static CompiledLootProfile compileProfile(
            LootProfileDefinition definition,
            Map<Identifier, net.sprocketgames.worldawakened.rarity.RarityDefinition> rarities) {
        List<CompiledCondition> conditions = compileConditions(definition.conditions());
        List<CompiledCondition> modConditions = compileConditions(definition.modConditions());
        StageFilter stageFilter = StageFilter.compile(definition.stageFilters());
        RarityFilter mutationRarityFilter = RarityFilter.compile(definition.mutationRarityFilters(), rarities);
        Optional<WorldAwakenedApotheosisTierFilter> apotheosisTierFilter =
                WorldAwakenedApotheosisTierFilter.compile(definition.apotheosisTierFilters());
        List<CompiledLootEntry> entries = compileEntries(definition.entries());
        LinkedHashSet<Identifier> targets = new LinkedHashSet<>(definition.targetLootTables());
        LinkedHashSet<Identifier> targetEntities = new LinkedHashSet<>(definition.authoring().targetEntities());
        LinkedHashSet<Identifier> eligibleDimensions = new LinkedHashSet<>(definition.authoring().eligibleDimensions());
        Optional<CompiledBonusXp> bonusXp = definition.authoring().bonusXp()
                .filter(LootBonusXpDefinition::enabled)
                .map(value -> new CompiledBonusXp(
                        value.enabled(),
                        value.mode(),
                        Math.max(0, value.minimum()),
                        Math.max(Math.max(0, value.minimum()), value.maximum()),
                        Math.max(0.0D, value.multiplier()),
                        clamp(value.chance(), 0.0D, 1.0D)));

        return new CompiledLootProfile(
                definition.id(),
                definition.profileType(),
                Set.copyOf(targets),
                Set.copyOf(targetEntities),
                Set.copyOf(eligibleDimensions),
                clamp(definition.authoring().itemChance(), 0.0D, 1.0D),
                bonusXp,
                List.copyOf(conditions),
                List.copyOf(modConditions),
                stageFilter,
                mutationRarityFilter,
                apotheosisTierFilter,
                definition.replaceMode(),
                entries,
                definition.configGate().map(value -> value.trim().toLowerCase(Locale.ROOT)).filter(value -> !value.isBlank()));
    }

    private static List<CompiledLootEntry> compileEntries(List<JsonElement> entries) {
        List<CompiledLootEntry> compiled = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            JsonElement raw = entries.get(index);
            if (!raw.isJsonObject()) {
                continue;
            }
            JsonObject object = raw.getAsJsonObject();
            if (!isNodeEnabled(object)) {
                continue;
            }
            String entryType = readString(object, "type").orElse("item").toLowerCase(Locale.ROOT);
            if (!"item".equals(entryType)) {
                continue;
            }
            Optional<Identifier> itemId = readIdentifier(object, "item", "id");
            if (itemId.isEmpty()) {
                continue;
            }
            int weight = Math.max(1, readInt(object, "weight").orElse(1));
            int min = Math.max(1, readInt(object, "min", "count").orElse(1));
            int max = Math.max(min, readInt(object, "max").orElse(min));
            compiled.add(new CompiledLootEntry(itemId.get(), weight, min, max, index));
        }
        return List.copyOf(compiled);
    }

    private static List<CompiledCondition> compileConditions(List<JsonElement> conditions) {
        List<CompiledCondition> compiled = new ArrayList<>();
        for (int index = 0; index < conditions.size(); index++) {
            JsonElement node = conditions.get(index);
            compileCondition(node, index).ifPresent(compiled::add);
        }
        return List.copyOf(compiled);
    }

    private static Optional<CompiledCondition> compileCondition(JsonElement node, int conditionIndex) {
        if (!node.isJsonObject()) {
            return Optional.empty();
        }
        JsonObject object = node.getAsJsonObject();
        if (!isNodeEnabled(object)) {
            return Optional.empty();
        }
        Optional<Identifier> typeId = readIdentifier(object, "type");
        if (typeId.isEmpty()) {
            return Optional.empty();
        }
        JsonObject parameters = readParametersObject(object);
        String path = typeId.get().getPath().toLowerCase(Locale.ROOT);
        ConditionKind kind = switch (path) {
            case "stage_unlocked" -> ConditionKind.STAGE_UNLOCKED;
            case "stage_locked" -> ConditionKind.STAGE_LOCKED;
            case "current_dimension" -> ConditionKind.CURRENT_DIMENSION;
            case "current_biome" -> ConditionKind.CURRENT_BIOME;
            case "world_day_gte" -> ConditionKind.WORLD_DAY_GTE;
            case "entity_type" -> ConditionKind.ENTITY_TYPE;
            case "entity_tag" -> ConditionKind.ENTITY_TAG;
            case "entity_not_boss" -> ConditionKind.ENTITY_NOT_BOSS;
            case "entity_is_mutated" -> ConditionKind.ENTITY_IS_MUTATED;
            case "loaded_mod" -> ConditionKind.LOADED_MOD;
            case "config_toggle_enabled" -> ConditionKind.CONFIG_TOGGLE_ENABLED;
            case "random_chance" -> ConditionKind.RANDOM_CHANCE;
            case "moon_phase" -> ConditionKind.MOON_PHASE;
            case "structure_context" -> ConditionKind.STRUCTURE_CONTEXT;
            case "invasion_active" -> ConditionKind.INVASION_ACTIVE;
            case "invasion_tag" -> ConditionKind.INVASION_TAG;
            case "loot_table" -> ConditionKind.LOOT_TABLE;
            case "event_type" -> ConditionKind.EVENT_TYPE;
            default -> ConditionKind.UNSUPPORTED;
        };

        Optional<Identifier> resourceRef = switch (kind) {
            case STAGE_UNLOCKED, STAGE_LOCKED -> readIdentifier(parameters, "stage");
            case CURRENT_DIMENSION -> readIdentifier(parameters, "dimension");
            case CURRENT_BIOME -> readIdentifier(parameters, "biome");
            case ENTITY_TYPE -> readIdentifier(parameters, "entity");
            case INVASION_ACTIVE -> readIdentifier(parameters, "profile_id", "profile");
            case LOOT_TABLE -> readIdentifier(parameters, "id");
            default -> Optional.empty();
        };
        Optional<TagMatcher> tagMatcher = kind == ConditionKind.ENTITY_TAG
                ? readTagMatcher(parameters, "tag")
                : Optional.empty();
        Optional<String> text = switch (kind) {
            case LOADED_MOD -> readString(parameters, "mod").map(value -> value.toLowerCase(Locale.ROOT));
            case CONFIG_TOGGLE_ENABLED -> readString(parameters, "config_gate").map(value -> value.toLowerCase(Locale.ROOT));
            case STRUCTURE_CONTEXT -> readString(parameters, "structure");
            case INVASION_TAG -> readString(parameters, "tag");
            case EVENT_TYPE -> readString(parameters, "event");
            default -> Optional.empty();
        };
        OptionalDouble value = switch (kind) {
            case WORLD_DAY_GTE -> readDouble(parameters, "value");
            case RANDOM_CHANCE -> readDouble(parameters, "chance");
            default -> OptionalDouble.empty();
        };
        Set<Integer> moonPhases = kind == ConditionKind.MOON_PHASE ? parseMoonPhases(parameters) : Set.of();
        return Optional.of(new CompiledCondition(
                typeId.get(),
                kind,
                resourceRef,
                tagMatcher,
                text,
                value,
                moonPhases,
                conditionIndex));
    }

    private static Set<Identifier> activeStageSnapshot(LootContextSnapshot context) {
        if (context.playerUuid().isPresent() && !context.playerStageSnapshot().isEmpty()) {
            return context.playerStageSnapshot();
        }
        return context.worldStageSnapshot();
    }

    private static boolean containsStage(
            Set<Identifier> activeStages,
            WorldAwakenedStageRegistry stageRegistry,
            Identifier requestedId) {
        Optional<Identifier> canonical = stageRegistry.resolveCanonicalId(requestedId);
        return activeStages.contains(canonical.orElse(requestedId));
    }

    private boolean isApotheosisSensitiveTarget(CompiledLootGraph graph, Identifier lootTableId) {
        if (lootTableId == null) {
            return false;
        }
        if (graph.apotheosisSensitiveTargets().contains(lootTableId)) {
            return true;
        }
        return "apotheosis".equals(lootTableId.getNamespace());
    }

    private static Map<String, Boolean> configToggles() {
        Map<String, Boolean> toggles = new LinkedHashMap<>();
        toggles.put("general.enable_mod", WorldAwakenedCommonConfig.ENABLE_MOD.get());
        toggles.put("general.debug_logging", WorldAwakenedCommonConfig.DEBUG_LOGGING.get());
        toggles.put("general.enable_debug_commands", WorldAwakenedCommonConfig.ENABLE_DEBUG_COMMANDS.get());
        toggles.put("loot.enable_loot_evolution", WorldAwakenedCommonConfig.ENABLE_LOOT_EVOLUTION.get());
        toggles.put("loot.inject_only", WorldAwakenedCommonConfig.INJECT_ONLY.get());
        toggles.put("loot.allow_entry_replacement", WorldAwakenedCommonConfig.ALLOW_ENTRY_REPLACEMENT.get());
        toggles.put("compat.apotheosis.enabled", WorldAwakenedCommonConfig.APOTHEOSIS_ENABLED.get());
        toggles.put("compat.apotheosis.allow_world_tier_loot_scaling", WorldAwakenedCommonConfig.ALLOW_WORLD_TIER_LOOT_SCALING.get());
        return Map.copyOf(toggles);
    }

    private String nextTraceId() {
        long value = traceCounter.incrementAndGet();
        return "WA-L" + Long.toHexString(value).toUpperCase(Locale.ROOT);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("worldawakened", path);
    }

    private static String formatRewardItems(List<RewardItem> items) {
        if (items.isEmpty()) {
            return "<none>";
        }
        return items.stream()
                .map(item -> item.itemId() + "x" + item.count())
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static double deterministicRoll(
            LootContextSnapshot context,
            Identifier ownerId,
            String traceSeed,
            String channel,
            int extraIndex) {
        long seed = 0x9E3779B97F4A7C15L;
        seed = mix(seed, context.sourceEventId().toString());
        seed = mix(seed, context.targetType().serialized());
        seed = mix(seed, context.targetId().toString());
        seed = mix(seed, context.lootTableId().map(Identifier::toString).orElse("<none>"));
        seed = mix(seed, context.entityTypeId().map(Identifier::toString).orElse("<none>"));
        seed = mix(seed, context.playerUuid().orElse("<none>"));
        seed = mix(seed, context.dimensionId().toString());
        seed = mix(seed, context.worldDay().isPresent() ? context.worldDay().getAsLong() : 0L);
        seed = mix(seed, traceSeed);
        seed = mix(seed, ownerId.toString());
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

    private static JsonObject readParametersObject(JsonObject node) {
        if (!node.has("parameters") || !node.get("parameters").isJsonObject()) {
            return new JsonObject();
        }
        return node.getAsJsonObject("parameters");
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
            if (!object.has(key)
                    || !object.get(key).isJsonPrimitive()
                    || !object.get(key).getAsJsonPrimitive().isNumber()) {
                continue;
            }
            return OptionalDouble.of(object.get(key).getAsDouble());
        }
        return OptionalDouble.empty();
    }

    private static Optional<Integer> readInt(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key)
                    || !object.get(key).isJsonPrimitive()
                    || !object.get(key).getAsJsonPrimitive().isNumber()) {
                continue;
            }
            return Optional.of(object.get(key).getAsInt());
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

    private static Optional<TagMatcher> readTagMatcher(JsonObject object, String key) {
        return readString(object, key).flatMap(TagMatcher::compile);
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

    public enum LootTargetType {
        LOOT_TABLE("loot_table"),
        ENTITY("entity"),
        CHEST("chest"),
        STRUCTURE("structure"),
        INVASION_REWARD("invasion_reward");

        private final String serialized;

        LootTargetType(String serialized) {
            this.serialized = serialized;
        }

        public String serialized() {
            return serialized;
        }

        public static Optional<LootTargetType> fromString(String raw) {
            if (raw == null) {
                return Optional.empty();
            }
            String normalized = raw.trim().toLowerCase(Locale.ROOT);
            for (LootTargetType value : values()) {
                if (value.serialized.equals(normalized)) {
                    return Optional.of(value);
                }
            }
            return Optional.empty();
        }

        public static List<String> serializedValues() {
            return List.of(
                    LOOT_TABLE.serialized,
                    ENTITY.serialized,
                    CHEST.serialized,
                    STRUCTURE.serialized,
                    INVASION_REWARD.serialized);
        }
    }

    public record LootRunResult(
            String traceId,
            Identifier sourceEventId,
            LootContextSnapshot context,
            List<Identifier> candidateProfiles,
            List<ProfileDecision> profileDecisions,
            List<ResolvedOperation> operations,
            List<RewardItem> finalOutcome,
            boolean appliedOnce,
            boolean liveApplied,
            boolean skipped,
            String skipCode,
            String skipDetail) {
        static LootRunResult skipped(
                String traceId,
                Identifier sourceEventId,
                LootContextSnapshot context,
                String code,
                String detail) {
            return new LootRunResult(
                    traceId,
                    sourceEventId,
                    context,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    false,
                    false,
                    true,
                    code,
                    detail);
        }

        LootRunResult withLiveApplied(boolean changed, List<RewardItem> updatedOutcome) {
            return new LootRunResult(
                    traceId,
                    sourceEventId,
                    context,
                    candidateProfiles,
                    profileDecisions,
                    operations,
                    List.copyOf(updatedOutcome),
                    appliedOnce,
                    changed,
                    skipped,
                    skipCode,
                    skipDetail);
        }
    }

    public record LootContextSnapshot(
            Identifier sourceEventId,
            LootTargetType targetType,
            Identifier targetId,
            Optional<Identifier> lootTableId,
            Optional<Identifier> entityTypeId,
            Set<Identifier> entityTags,
            boolean entityIsBoss,
            boolean entityIsMutated,
            Set<Identifier> mutationTags,
            Optional<Identifier> mutationRarity,
            Optional<String> playerUuid,
            Optional<String> playerName,
            Identifier dimensionId,
            Optional<Identifier> biomeId,
            Optional<String> structureContext,
            OptionalLong worldDay,
            Set<Identifier> worldStageSnapshot,
            Set<Identifier> playerStageSnapshot,
            WorldAwakenedStageRegistry stageRegistry,
            boolean invasionActive,
            Optional<Identifier> invasionProfileId,
            Set<String> invasionTags,
            boolean apotheosisCompatActive,
            OptionalDouble apotheosisWorldTier,
            Optional<String> apotheosisTierDetail,
            Set<String> loadedMods,
            Map<String, Boolean> configToggles,
            String traceSeed,
            boolean debugEvaluation) {
        /** Backwards-compatible constructor for callers without a mob mutation rarity context. */
        public LootContextSnapshot(
                Identifier sourceEventId, LootTargetType targetType, Identifier targetId,
                Optional<Identifier> lootTableId, Optional<Identifier> entityTypeId,
                Set<Identifier> entityTags, boolean entityIsBoss, boolean entityIsMutated,
                Set<Identifier> mutationTags, Optional<String> playerUuid, Optional<String> playerName,
                Identifier dimensionId, Optional<Identifier> biomeId, Optional<String> structureContext,
                OptionalLong worldDay, Set<Identifier> worldStageSnapshot,
                Set<Identifier> playerStageSnapshot, WorldAwakenedStageRegistry stageRegistry,
                boolean invasionActive, Optional<Identifier> invasionProfileId, Set<String> invasionTags,
                boolean apotheosisCompatActive, OptionalDouble apotheosisWorldTier, Optional<String> apotheosisTierDetail,
                Set<String> loadedMods, Map<String, Boolean> configToggles, String traceSeed, boolean debugEvaluation) {
            this(sourceEventId, targetType, targetId, lootTableId, entityTypeId, entityTags, entityIsBoss,
                    entityIsMutated, mutationTags, Optional.empty(), playerUuid, playerName, dimensionId, biomeId,
                    structureContext, worldDay, worldStageSnapshot, playerStageSnapshot, stageRegistry, invasionActive,
                    invasionProfileId, invasionTags, apotheosisCompatActive, apotheosisWorldTier, apotheosisTierDetail,
                    loadedMods, configToggles, traceSeed, debugEvaluation);
        }

        static LootContextSnapshot empty() {
            return new LootContextSnapshot(
                    EVENT_DEBUG_EVALUATE,
                    LootTargetType.LOOT_TABLE,
                    Identifier.fromNamespaceAndPath("worldawakened", "empty"),
                    Optional.empty(),
                    Optional.empty(),
                    Set.of(),
                    false,
                    false,
                    Set.of(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Identifier.fromNamespaceAndPath("minecraft", "overworld"),
                    Optional.empty(),
                    Optional.empty(),
                    OptionalLong.empty(),
                    Set.of(),
                    Set.of(),
                    WorldAwakenedStageRegistry.empty(),
                    false,
                    Optional.empty(),
                    Set.of(),
                    false,
                    OptionalDouble.empty(),
                    Optional.of("context_empty"),
                    Set.of(),
                    Map.of(),
                    "none",
                    true);
        }
    }

    public record ProfileDecision(
            Identifier profileId,
            boolean matched,
            String reasonCategory,
            String detail,
            String diagnosticCode,
            LootReplaceMode requestedMode,
            LootReplaceMode resolvedMode,
            boolean apotheosisSensitiveTarget,
            Optional<RewardItem> selectedReward,
            String fallbackAction) {
        static ProfileDecision rejected(
                Identifier profileId,
                String reasonCategory,
                String detail,
                String diagnosticCode,
                LootReplaceMode requestedMode,
                LootReplaceMode resolvedMode,
                boolean sensitiveTarget,
                String fallbackAction) {
            return new ProfileDecision(
                    profileId,
                    false,
                    reasonCategory,
                    detail,
                    diagnosticCode,
                    requestedMode,
                    resolvedMode,
                    sensitiveTarget,
                    Optional.empty(),
                    fallbackAction);
        }

        static ProfileDecision matched(
                Identifier profileId,
                LootReplaceMode resolvedMode,
                LootReplaceMode requestedMode,
                RewardItem selectedReward,
                boolean sensitiveTarget,
                String fallbackAction,
                String diagnosticCode,
                String detail) {
            return new ProfileDecision(
                    profileId,
                    true,
                    "matched",
                    detail,
                    diagnosticCode,
                    requestedMode,
                    resolvedMode,
                    sensitiveTarget,
                    Optional.of(selectedReward),
                    fallbackAction);
        }
    }

    public record RewardItem(Identifier itemId, int count) {
    }

    public record ResolvedOperation(
            Identifier profileId,
            LootReplaceMode mode,
            RewardItem selectedReward,
            String fallbackAction) {
    }

    private record ModeResolution(
            boolean blocked,
            LootReplaceMode resolvedMode,
            String diagnosticCode,
            String detail,
            String fallbackAction) {
        static ModeResolution allowed(
                LootReplaceMode resolvedMode,
                String diagnosticCode,
                String detail,
                String fallbackAction) {
            return new ModeResolution(false, resolvedMode, diagnosticCode, detail, fallbackAction);
        }

        static ModeResolution blocked(
                LootReplaceMode requestedMode,
                String diagnosticCode,
                String detail,
                String fallbackAction) {
            return new ModeResolution(true, requestedMode, diagnosticCode, detail, fallbackAction);
        }
    }

    private record CompiledLootGraph(
            Map<Identifier, CompiledLootProfile> profilesById,
            Map<Identifier, List<CompiledLootProfile>> profilesByTargetLootTable,
            Map<Identifier, List<CompiledLootProfile>> profilesByTargetEntity,
            List<Identifier> orderedProfileIds,
            Set<Identifier> apotheosisSensitiveTargets) {
        static CompiledLootGraph empty() {
            return new CompiledLootGraph(Map.of(), Map.of(), Map.of(), List.of(), Set.of());
        }
    }

    private record CachedCompiledLoot(
            long generation,
            CompiledLootGraph graph) {
    }

    private record CompiledLootProfile(
            Identifier id,
            LootProfileType profileType,
            Set<Identifier> targetLootTables,
            Set<Identifier> targetEntities,
            Set<Identifier> eligibleDimensions,
            double itemChance,
            Optional<CompiledBonusXp> bonusXp,
            List<CompiledCondition> conditions,
            List<CompiledCondition> modConditions,
            StageFilter stageFilter,
            RarityFilter mutationRarityFilter,
            Optional<WorldAwakenedApotheosisTierFilter> apotheosisTierFilter,
            LootReplaceMode replaceMode,
            List<CompiledLootEntry> entries,
            Optional<String> configGate) {
        boolean appliesTo(LootTargetType targetType) {
            return switch (profileType) {
                case MOB -> targetType == LootTargetType.ENTITY;
                case CHEST -> targetType == LootTargetType.CHEST || targetType == LootTargetType.LOOT_TABLE;
            };
        }
    }

    private record CompiledBonusXp(
            boolean enabled,
            LootBonusXpMode mode,
            int minimum,
            int maximum,
            double multiplier,
            double chance) {
    }

    private record CompiledLootEntry(
            Identifier itemId,
            int weight,
            int minCount,
            int maxCount,
            int authoredIndex) {
    }

    private record CompiledCondition(
            Identifier typeId,
            ConditionKind kind,
            Optional<Identifier> resourceRef,
            Optional<TagMatcher> tagMatcher,
            Optional<String> text,
            OptionalDouble value,
            Set<Integer> intValues,
            int conditionIndex) {
    }

    private enum ConditionKind {
        STAGE_UNLOCKED,
        STAGE_LOCKED,
        CURRENT_DIMENSION,
        CURRENT_BIOME,
        WORLD_DAY_GTE,
        ENTITY_TYPE,
        ENTITY_TAG,
        ENTITY_NOT_BOSS,
        ENTITY_IS_MUTATED,
        LOADED_MOD,
        CONFIG_TOGGLE_ENABLED,
        RANDOM_CHANCE,
        MOON_PHASE,
        STRUCTURE_CONTEXT,
        INVASION_ACTIVE,
        INVASION_TAG,
        LOOT_TABLE,
        EVENT_TYPE,
        UNSUPPORTED
    }

    private record EntityContext(
            Identifier entityId,
            Set<Identifier> entityTags,
            String mobCategory) implements WorldAwakenedEntityContextView {
    }

    private static final class StageFilter {
        private final Set<Identifier> requiredAll;
        private final Set<Identifier> requiredAny;
        private final Set<Identifier> excluded;

        private StageFilter(Set<Identifier> requiredAll, Set<Identifier> requiredAny, Set<Identifier> excluded) {
            this.requiredAll = requiredAll;
            this.requiredAny = requiredAny;
            this.excluded = excluded;
        }

        static StageFilter compile(Optional<JsonElement> raw) {
            if (raw.isEmpty()) {
                return empty();
            }
            JsonElement element = raw.get();
            LinkedHashSet<Identifier> requiredAll = new LinkedHashSet<>();
            LinkedHashSet<Identifier> requiredAny = new LinkedHashSet<>();
            LinkedHashSet<Identifier> excluded = new LinkedHashSet<>();

            if (element.isJsonPrimitive()) {
                Identifier stageId = Identifier.tryParse(element.getAsString());
                if (stageId != null) {
                    requiredAll.add(stageId);
                }
            } else if (element.isJsonArray()) {
                for (JsonElement child : element.getAsJsonArray()) {
                    if (!child.isJsonPrimitive()) {
                        continue;
                    }
                    Identifier stageId = Identifier.tryParse(child.getAsString());
                    if (stageId != null) {
                        requiredAll.add(stageId);
                    }
                }
            } else if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                readStageSet(object, requiredAll, "stage", "required_stage", "required_stages", "stages", "all_of");
                readStageSet(object, requiredAny, "required_any", "any_of", "one_of");
                readStageSet(object, excluded, "excluded", "excluded_stages", "none_of");
            }
            return new StageFilter(Set.copyOf(requiredAll), Set.copyOf(requiredAny), Set.copyOf(excluded));
        }

        static StageFilter empty() {
            return new StageFilter(Set.of(), Set.of(), Set.of());
        }

        boolean matches(Set<Identifier> activeStages, WorldAwakenedStageRegistry stageRegistry) {
            for (Identifier requiredStage : requiredAll) {
                if (!containsStage(activeStages, stageRegistry, requiredStage)) {
                    return false;
                }
            }
            if (!requiredAny.isEmpty()) {
                boolean anyMatched = false;
                for (Identifier stage : requiredAny) {
                    if (containsStage(activeStages, stageRegistry, stage)) {
                        anyMatched = true;
                        break;
                    }
                }
                if (!anyMatched) {
                    return false;
                }
            }
            for (Identifier stage : excluded) {
                if (containsStage(activeStages, stageRegistry, stage)) {
                    return false;
                }
            }
            return true;
        }

        private static void readStageSet(JsonObject object, Set<Identifier> collector, String... keys) {
            for (String key : keys) {
                if (!object.has(key)) {
                    continue;
                }
                JsonElement raw = object.get(key);
                if (raw.isJsonPrimitive()) {
                    Identifier parsed = Identifier.tryParse(raw.getAsString());
                    if (parsed != null) {
                        collector.add(parsed);
                    }
                    continue;
                }
                if (!raw.isJsonArray()) {
                    continue;
                }
                for (JsonElement element : raw.getAsJsonArray()) {
                    if (!element.isJsonPrimitive()) {
                        continue;
                    }
                    Identifier parsed = Identifier.tryParse(element.getAsString());
                    if (parsed != null) {
                        collector.add(parsed);
                    }
                }
            }
        }
    }

    /** Rarity eligibility only; it deliberately does not alter item chance, quantity, or weight. */
    private static final class RarityFilter {
        private final Set<Identifier> anyOf;
        private final Set<Identifier> excluded;
        private final OptionalInt minimumPower;
        private final Map<Identifier, Integer> rarityMinimumPowers;

        private RarityFilter(
                Set<Identifier> anyOf,
                Set<Identifier> excluded,
                OptionalInt minimumPower,
                Map<Identifier, Integer> rarityMinimumPowers) {
            this.anyOf = anyOf;
            this.excluded = excluded;
            this.minimumPower = minimumPower;
            this.rarityMinimumPowers = rarityMinimumPowers;
        }

        static RarityFilter compile(
                Optional<JsonElement> raw,
                Map<Identifier, net.sprocketgames.worldawakened.rarity.RarityDefinition> rarities) {
            if (raw.isEmpty()) return empty();
            LinkedHashSet<Identifier> anyOf = new LinkedHashSet<>();
            LinkedHashSet<Identifier> excluded = new LinkedHashSet<>();
            Optional<Identifier> minimumRarity = Optional.empty();
            JsonElement element = raw.get();
            if (element.isJsonPrimitive()) {
                add(element, anyOf);
            } else if (element.isJsonArray()) {
                for (JsonElement child : element.getAsJsonArray()) add(child, anyOf);
            } else if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                add(object.get("rarity"), anyOf);
                add(object.get("rarities"), anyOf);
                add(object.get("any_of"), anyOf);
                add(object.get("one_of"), anyOf);
                add(object.get("none_of"), excluded);
                add(object.get("excluded"), excluded);
                minimumRarity = readIdentifier(object, "minimum_rarity", "min_rarity", "minimum");
            }
            OptionalInt minimumPower = minimumRarity
                    .map(rarities::get)
                    .filter(net.sprocketgames.worldawakened.rarity.RarityDefinition::enabled)
                    .map(net.sprocketgames.worldawakened.rarity.RarityDefinition::minimumPower)
                    .map(OptionalInt::of)
                    .orElseGet(OptionalInt::empty);
            Map<Identifier, Integer> thresholds = new LinkedHashMap<>();
            rarities.values().stream()
                    .filter(net.sprocketgames.worldawakened.rarity.RarityDefinition::enabled)
                    .forEach(definition -> thresholds.put(definition.id(), definition.minimumPower()));
            return new RarityFilter(Set.copyOf(anyOf), Set.copyOf(excluded), minimumPower, Map.copyOf(thresholds));
        }

        static RarityFilter empty() {
            return new RarityFilter(Set.of(), Set.of(), OptionalInt.empty(), Map.of());
        }

        boolean matches(Optional<Identifier> rarity) {
            if (anyOf.isEmpty() && excluded.isEmpty() && minimumPower.isEmpty()) return true;
            if (rarity.isEmpty()) return false;
            if (excluded.contains(rarity.get())) return false;
            if (!anyOf.isEmpty() && !anyOf.contains(rarity.get())) return false;
            return minimumPower.isEmpty()
                    || Optional.ofNullable(rarityMinimumPowers.get(rarity.get()))
                    .filter(power -> power >= minimumPower.getAsInt())
                    .isPresent();
        }

        private static void add(JsonElement raw, Set<Identifier> destination) {
            if (raw == null) return;
            if (raw.isJsonPrimitive()) {
                Identifier parsed = Identifier.tryParse(raw.getAsString());
                if (parsed != null) destination.add(parsed);
                return;
            }
            if (raw.isJsonArray()) {
                for (JsonElement element : raw.getAsJsonArray()) add(element, destination);
            }
        }
    }

    private record TagMatcher(
            Optional<Identifier> exactTag,
            Optional<String> namespaceWildcard) {
        static Optional<TagMatcher> compile(String raw) {
            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            String value = raw.startsWith("#") ? raw.substring(1) : raw;
            if (value.endsWith(":*")) {
                String namespace = value.substring(0, value.length() - 2).toLowerCase(Locale.ROOT);
                if (namespace.isBlank()) {
                    return Optional.empty();
                }
                return Optional.of(new TagMatcher(Optional.empty(), Optional.of(namespace)));
            }
            Identifier exact = Identifier.tryParse(value);
            if (exact == null) {
                return Optional.empty();
            }
            return Optional.of(new TagMatcher(Optional.of(exact), Optional.empty()));
        }

        boolean matches(Set<Identifier> entityTags) {
            if (exactTag.isPresent()) {
                return entityTags.contains(exactTag.get());
            }
            if (namespaceWildcard.isPresent()) {
                String namespace = namespaceWildcard.get();
                for (Identifier tag : entityTags) {
                    if (tag.getNamespace().equals(namespace)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }
}
