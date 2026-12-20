package net.sprocketgames.worldawakened.progression.trigger;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.common.NeoForge;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService;
import net.sprocketgames.worldawakened.data.definition.SourceScope;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.progression.WorldAwakenedMutableTriggerState;
import net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionOwner;
import net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionState;
import net.sprocketgames.worldawakened.progression.WorldAwakenedPlayerProgressionSavedData;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageMutationResult;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageMutationStatus;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData;
import net.sprocketgames.worldawakened.progression.event.WorldAwakenedNamedTriggerEvent;
import net.sprocketgames.worldawakened.rules.WorldAwakenedRuleRunResult;
import net.sprocketgames.worldawakened.rules.WorldAwakenedRuleService;
import net.sprocketgames.worldawakened.spawning.selector.WorldAwakenedEntityContextView;

public final class WorldAwakenedTriggerService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Comparator<CompiledTriggerAction> ACTION_PRIORITY_ORDER = Comparator
            .comparingInt(CompiledTriggerAction::priority)
            .reversed()
            .thenComparingInt(CompiledTriggerAction::authoredIndex);

    private final WorldAwakenedDatapackService datapackService;
    private final WorldAwakenedStageService stageService;
    private final WorldAwakenedRuleService ruleService;
    private final WorldAwakenedAscensionService ascensionService;

    public WorldAwakenedTriggerService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService,
            WorldAwakenedRuleService ruleService,
            WorldAwakenedAscensionService ascensionService) {
        this.datapackService = datapackService;
        this.stageService = stageService;
        this.ruleService = ruleService;
        this.ascensionService = ascensionService;
    }

    public WorldAwakenedTriggerRunResult onPlayerEnteredDimension(ServerPlayer player, Identifier dimensionId) {
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState playerState =
                WorldAwakenedPlayerProgressionSavedData.get(player.level()).getOrCreate(player.getUUID());
        if (playerState.visitedDimensions().add(dimensionId)) {
            playerState.markDirty();
        }
        return evaluateAndApply(new TriggerEventContext(
                WorldAwakenedTriggerTypes.PLAYER_ENTER_DIMENSION,
                player.level(),
                player,
                null,
                dimensionId,
                Optional.empty(),
                Optional.empty(),
                Set.of(),
                false,
                Optional.empty(), Optional.empty()),
                Optional.empty(),
                true);
    }

    public WorldAwakenedTriggerRunResult onAdvancementCompleted(ServerPlayer player, Identifier advancementId) {
        return evaluateAndApply(advancementContext(player, advancementId), Optional.empty(), true);
    }

    private static TriggerEventContext advancementContext(ServerPlayer player, Identifier advancementId) {
        return new TriggerEventContext(
                WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED,
                player.level(),
                player,
                null,
                player.level().dimension().identifier(),
                Optional.of(advancementId),
                Optional.empty(),
                Set.of(),
                false,
                Optional.empty(), Optional.empty());
    }

    public void onMembershipChanged(ServerPlayer player) {
        reconcileCompletedAdvancementTriggers(player);
        // An established party may have unlocked the stage before this player joined.
        ascensionService.grantEligibleOffersForPlayer(player.level(), player, "automatic_reconcile", "membership_change");
    }

    public int reconcileCompletedAdvancementTriggers(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        Set<String> consumed = readTriggerSnapshots(player.level(), player)
                .playerSnapshot()
                .consumedOneShotRules();
        record Completion(Identifier id, Instant when, WorldAwakenedTriggerMatcher.Index matcher) {}
        var completed = new ArrayList<Completion>();
        for (var entry : index(snapshot).recovery().entrySet()) {
            if (!entry.getValue().needsRecovery(consumed)) continue;
            Identifier advancementId = entry.getKey();
            var advancement = player.level().getServer().getAdvancements().get(advancementId);
            if (advancement == null) continue;
            var progress = player.getAdvancements().getOrStartProgress(advancement);
            if (progress.isDone()) {
                completed.add(new Completion(advancementId, completionTime(advancement.value().requirements(), progress),
                        entry.getValue()));
            }
        }
        // Preserve campaign order across distinct events. Equal timestamps retain compiled priority order.
        completed.sort(Comparator.comparing(Completion::when));
        int replayed = 0;
        for (var completion : completed) {
            var result = evaluateAndApply(snapshot, advancementContext(player, completion.id()),
                    Optional.empty(), false, completion.matcher());
            if (result.executedRules() > 0) {
                replayed++;
            }
        }
        return replayed;
    }

    static Instant completionTime(AdvancementRequirements requirements, AdvancementProgress progress) {
        // Each OR group is satisfied by its earliest grant. The last required group completes the advancement.
        Instant completion = Instant.MIN;
        for (var group : requirements.requirements()) {
            Instant first = Instant.MAX;
            for (var name : group) {
                var criterion = progress.getCriterion(name);
                if (criterion == null) continue;
                var granted = criterion.getObtained();
                if (granted != null && granted.isBefore(first)) first = granted;
            }
            if (first.isAfter(completion)) completion = first;
        }
        return completion;
    }

    /** Replays only inspectable evidence when a player joins; it does not invent historical kills or manual events. */
    public int reconcileInspectableTriggers(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        int replayed = reconcileCompletedAdvancementTriggers(player);
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState playerState =
                WorldAwakenedPlayerProgressionSavedData.get(player.level()).getOrCreate(player.getUUID());
        LinkedHashSet<Identifier> dimensions = new LinkedHashSet<>(playerState.visitedDimensions());
        dimensions.add(player.level().dimension().identifier());
        for (Identifier dimension : dimensions) {
            if (onPlayerEnteredDimension(player, dimension).executedRules() > 0) {
                replayed++;
            }
        }
        if (onWorldDayMilestone(player.level(), player).executedRules() > 0) {
            replayed++;
        }
        return replayed;
    }

    public WorldAwakenedTriggerRunResult onEntityKilled(ServerLevel level, ServerPlayer killer, Entity killedEntity) {
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        Identifier entityId = BuiltInRegistries.ENTITY_TYPE.getKey(killedEntity.getType());
        Set<Identifier> entityTags = collectEntityTags(killedEntity);
        boolean mappedBoss = snapshot
                .data()
                .bossClassifier()
                .isBoss(new EntityContext(entityId, entityTags, mobCategory(killedEntity)));

        WorldAwakenedTriggerRunResult entityKilledResult = evaluateAndApply(snapshot, new TriggerEventContext(
                WorldAwakenedTriggerTypes.ENTITY_KILLED,
                level,
                killer,
                killedEntity,
                level.dimension().identifier(),
                Optional.empty(),
                Optional.of(entityId),
                entityTags,
                mappedBoss,
                Optional.empty(), Optional.empty()),
                Optional.empty(),
                true);

        WorldAwakenedTriggerRunResult bossKilledResult = evaluateAndApply(snapshot, new TriggerEventContext(
                WorldAwakenedTriggerTypes.BOSS_KILLED,
                level,
                killer,
                killedEntity,
                level.dimension().identifier(),
                Optional.empty(),
                Optional.of(entityId),
                entityTags,
                mappedBoss,
                Optional.empty(), Optional.empty()),
                Optional.empty(),
                false);

        return sum(entityKilledResult, bossKilledResult);
    }

    public WorldAwakenedTriggerRunResult onItemCrafted(ServerPlayer player, Identifier item) {
        return onWork(player, WorldAwakenedTriggerTypes.ITEM_CRAFTED, item);
    }

    public WorldAwakenedTriggerRunResult onBlockPlaced(ServerPlayer player, Identifier block) {
        return onWork(player, WorldAwakenedTriggerTypes.BLOCK_PLACED, block);
    }

    public WorldAwakenedTriggerRunResult onBlockBroken(ServerPlayer player, Identifier block) {
        return onWork(player, WorldAwakenedTriggerTypes.BLOCK_BROKEN, block);
    }

    private WorldAwakenedTriggerRunResult onWork(ServerPlayer player, Identifier event, Identifier target) {
        return evaluateAndApply(new TriggerEventContext(event, player.level(), player, null, player.level().dimension().identifier(),
                Optional.empty(), Optional.empty(), Set.of(), false, Optional.empty(), Optional.of(target)), Optional.empty(), true);
    }

    public WorldAwakenedTriggerRunResult onWorldDayMilestone(ServerLevel level) {
        WorldAwakenedTriggerRunResult result = evaluateAndApply(new TriggerEventContext(
                WorldAwakenedTriggerTypes.WORLD_DAY_MILESTONE,
                level,
                null,
                null,
                level.dimension().identifier(),
                Optional.empty(),
                Optional.empty(),
                Set.of(),
                false,
                Optional.empty(), Optional.empty()),
                Optional.empty(),
                true);
        if (level.getServer() != null) {
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                result = sum(result, onWorldDayMilestone(level, player));
            }
        }
        return result;
    }

    private WorldAwakenedTriggerRunResult onWorldDayMilestone(ServerLevel level, ServerPlayer player) {
        return evaluateAndApply(new TriggerEventContext(
                WorldAwakenedTriggerTypes.WORLD_DAY_MILESTONE,
                level,
                player,
                null,
                player.level().dimension().identifier(),
                Optional.empty(),
                Optional.empty(),
                Set.of(),
                false,
                Optional.empty(), Optional.empty()),
                Optional.empty(),
                true);
    }

    public WorldAwakenedTriggerRunResult fireManualTrigger(ServerLevel level, ServerPlayer player, Identifier triggerRuleId) {
        return evaluateAndApply(new TriggerEventContext(
                WorldAwakenedTriggerTypes.MANUAL_DEBUG,
                level,
                player,
                null,
                level.dimension().identifier(),
                Optional.empty(),
                Optional.empty(),
                Set.of(),
                false,
                Optional.of(triggerRuleId), Optional.empty()),
                Optional.of(triggerRuleId),
                true);
    }

    private WorldAwakenedTriggerRunResult evaluateAndApply(
            TriggerEventContext eventContext,
            Optional<Identifier> targetedRuleId,
            boolean runRules) {
        return evaluateAndApply(datapackService.currentSnapshot(), eventContext, targetedRuleId, runRules);
    }

    private WorldAwakenedTriggerRunResult evaluateAndApply(
            WorldAwakenedDatapackSnapshot pinnedSnapshot,
            TriggerEventContext eventContext,
            Optional<Identifier> targetedRuleId,
            boolean runRules) {
        return evaluateAndApply(pinnedSnapshot, eventContext, targetedRuleId, runRules, null);
    }

    private WorldAwakenedTriggerRunResult evaluateAndApply(
            WorldAwakenedDatapackSnapshot pinnedSnapshot,
            TriggerEventContext eventContext,
            Optional<Identifier> targetedRuleId,
            boolean runRules,
            WorldAwakenedTriggerMatcher.Index recoveryMatcher) {
        WorldAwakenedDatapackSnapshot snapshot = datapackService.pinSnapshot(
                pinnedSnapshot,
                "trigger.evaluate_and_apply:" + eventContext.triggerType());

        TriggerIndex index = index(snapshot);
        var matcher = recoveryMatcher == null ? index.matcher() : recoveryMatcher;
        if (!matcher.accepts(eventContext.triggerType()) && (!runRules || snapshot.data().rules().isEmpty())) {
            return WorldAwakenedTriggerRunResult.empty();
        }
        long nowMillis = System.currentTimeMillis();
        StageSnapshots stageSnapshots = readStageSnapshots(eventContext.level(), eventContext.player());
        TriggerStateSnapshots triggerSnapshots = readTriggerSnapshots(eventContext.level(), eventContext.player());
        WorldAwakenedStageRegistry stageRegistry = stageService.stageRegistry();

        WorldAwakenedTriggerMatchResult matchResult = snapshot.data().triggerRules().isEmpty()
                ? new WorldAwakenedTriggerMatchResult(0, List.of())
                : matcher.match(
                        stageRegistry,
                        new WorldAwakenedTriggerMatchContext(
                                eventContext.triggerType(),
                                targetedRuleId,
                                eventContext.player() != null,
                                eventContext.dimensionId(),
                                eventContext.advancementId(),
                                eventContext.entityId(),
                                eventContext.entityTags(),
                                eventContext.bossFlagMapMatch(),
                                eventContext.manualTriggerId(),
                                nowMillis,
                                stageSnapshots.worldStageSnapshot(),
                                stageSnapshots.playerStageSnapshot(),
                                triggerSnapshots.worldSnapshot(),
                                triggerSnapshots.playerSnapshot(),
                                Math.max(0L, eventContext.level().getOverworldClockTime() / 24_000L), eventContext.targetId()));

        int stageUnlocks = 0;
        int stageLocks = 0;
        int emittedEvents = 0;
        int counterUpdates = 0;
        int executedRules = 0;

        for (WorldAwakenedTriggerMatchResult.MatchedRule matchedRule : matchResult.matchedRules()) {
            TriggerRuleDefinition rule = matchedRule.rule();
            SourceScope scope = matchedRule.effectiveScope();
            WorldAwakenedMutableTriggerState liveTriggerState = selectLiveTriggerState(eventContext.level(), eventContext.player(), scope);
            if (liveTriggerState == null) {
                continue;
            }

            executedRules++;
            ServerPlayer scopedPlayer = scope == SourceScope.PLAYER ? eventContext.player() : null;
            actionLoop:
            for (CompiledTriggerAction action : index.actions().get(rule.id())) {
                switch (action.actionPath()) {
                    case "record_unlock_condition" -> {
                        WorldAwakenedMutableTriggerState progressState = selectProgressTriggerState(
                                eventContext.level(), eventContext.player());
                        if (progressState == null) {
                            break actionLoop;
                        }
                        String groupToken = action.groupToken();
                        String conditionToken = action.conditionToken();
                        List<String> conditionTokens = action.conditionTokens();
                        boolean requireAll = !action.any();
                        WorldAwakenedUnlockConditionProgress.Result progress =
                                WorldAwakenedUnlockConditionProgress.record(
                                        progressState.triggerCounters(), groupToken, conditionToken,
                                        conditionTokens, requireAll);
                        if (progress.newlyRecorded()) {
                            progressState.markDirty();
                            counterUpdates++;
                        }
                        if (!progress.satisfied()) {
                            break actionLoop;
                        }
                    }
                    case "unlock_stage" -> {
                        Optional<Identifier> stageIdOpt = action.resource();
                        if (stageIdOpt.isEmpty()) {
                            continue;
                        }
                        WorldAwakenedStageMutationResult result = stageService.unlockStage(
                                eventContext.level(),
                                eventContext.player(),
                                stageIdOpt.get(),
                                "trigger:" + rule.id());
                        if (result.status() == WorldAwakenedStageMutationStatus.UNLOCKED) {
                            stageUnlocks++;
                        }
                    }
                    case "lock_stage" -> {
                        Optional<Identifier> stageIdOpt = action.resource();
                        if (stageIdOpt.isEmpty()) {
                            continue;
                        }
                        WorldAwakenedStageMutationResult result = stageService.lockStage(
                                eventContext.level(),
                                eventContext.player(),
                                stageIdOpt.get());
                        if (result.status() == WorldAwakenedStageMutationStatus.LOCKED) {
                            stageLocks++;
                        }
                    }
                    case "emit_named_event" -> {
                        Optional<Identifier> eventIdOpt = action.resource();
                        if (eventIdOpt.isEmpty()) {
                            continue;
                        }
                        NeoForge.EVENT_BUS.post(new WorldAwakenedNamedTriggerEvent(
                                eventContext.level(),
                                scopedPlayer,
                                rule.id(),
                                eventIdOpt.get(),
                                scope));
                        emittedEvents++;
                    }
                    case "increment_counter" -> {
                        String counterKey = action.counter()
                                .orElse(rule.id().toString());
                        int amount = action.amount();
                        liveTriggerState.triggerCounters().merge(counterKey, amount, Integer::sum);
                        liveTriggerState.markDirty();
                        counterUpdates++;
                    }
                    case "send_warning_message" -> {
                        if (scopedPlayer == null) {
                            continue;
                        }
                        String message = action.message();
                        if (!message.isBlank()) {
                            scopedPlayer.sendSystemMessage(Component.literal(message));
                        }
                    }
                    case "grant_narrative" -> {
                        if (scopedPlayer != null && action.resource().isPresent())
                            net.sprocketgames.worldawakened.narrative.Narratives.deliver(scopedPlayer, action.resource().get());
                    }
                    case "grant_ascension_offer" -> {
                        if (scopedPlayer == null) {
                            continue;
                        }
                        Optional<Identifier> offerId = action.resource();
                        if (offerId.isEmpty()) {
                            continue;
                        }
                        ascensionService.grantOfferFromRule(
                                eventContext.level(),
                                scopedPlayer,
                                offerId.get(),
                                "trigger:" + rule.id());
                    }
                    default -> WorldAwakenedLog.debug(
                            LOGGER,
                            WorldAwakenedLogCategory.PIPELINE,
                            "Skipping unsupported trigger action {} on {}",
                            action.typeId(),
                            rule.id());
                }
            }

            long cooldownDuration = index.cooldowns().get(rule.id());
            if (cooldownDuration > 0L) {
                liveTriggerState.triggerCooldowns().put(rule.id().toString(), nowMillis + cooldownDuration);
                liveTriggerState.markDirty();
            }
            if (rule.oneShot()) {
                liveTriggerState.consumedOneShotTriggers().add(rule.id().toString());
                liveTriggerState.markDirty();
            }
        }

        WorldAwakenedRuleRunResult ruleResult = runRules
                ? ruleService.evaluate(new WorldAwakenedRuleService.RuleEventContext(
                        eventContext.triggerType().toString(),
                        eventContext.level(),
                        eventContext.player(),
                        eventContext.entity(),
                        eventContext.dimensionId(),
                        eventContext.entityTags(),
                        eventContext.bossFlagMapMatch(),
                        false,
                        nowMillis,
                        eventContext.level().getGameTime(),
                        stageSnapshots.worldStageSnapshot(),
                        stageSnapshots.playerStageSnapshot(),
                        Optional.empty()))
                : WorldAwakenedRuleRunResult.empty("none");

        return new WorldAwakenedTriggerRunResult(
                ruleResult.traceId(),
                matchResult.evaluatedRules(),
                matchResult.matchedCount(),
                executedRules,
                stageUnlocks,
                stageLocks,
                emittedEvents,
                counterUpdates,
                ruleResult.evaluatedRules(),
                ruleResult.matchedRules(),
                ruleResult.executedRules(),
                ruleResult.stageUnlocks(),
                ruleResult.stageLocks());
    }

    private StageSnapshots readStageSnapshots(ServerLevel level, ServerPlayer player) {
        Set<Identifier> worldStages = stageService.getUnlockedStages(level);
        Set<Identifier> playerStages = player == null ? Set.of() : stageService.getUnlockedStages(level, player);
        return new StageSnapshots(worldStages, playerStages);
    }

    private TriggerStateSnapshots readTriggerSnapshots(ServerLevel level, ServerPlayer player) {
        WorldAwakenedWorldProgressionSavedData worldData = WorldAwakenedWorldProgressionSavedData.get(level);
        WorldAwakenedTriggerStateSnapshot worldSnapshot = new WorldAwakenedTriggerStateSnapshot(
                Map.copyOf(worldData.triggerCooldowns()),
                Set.copyOf(worldData.consumedOneShotTriggers()));

        if (player == null) {
            return new TriggerStateSnapshots(worldSnapshot, WorldAwakenedTriggerStateSnapshot.empty());
        }

        WorldAwakenedProgressionState playerState = stageService.progressionState(level, player);
        WorldAwakenedTriggerStateSnapshot playerSnapshot = new WorldAwakenedTriggerStateSnapshot(
                Map.copyOf(playerState.triggerCooldowns()),
                Set.copyOf(playerState.consumedOneShotTriggers()));
        return new TriggerStateSnapshots(worldSnapshot, playerSnapshot);
    }

    private WorldAwakenedMutableTriggerState selectLiveTriggerState(
            ServerLevel level,
            ServerPlayer player,
            SourceScope scope) {
        if (scope == SourceScope.PLAYER && player == null) return null;
        return stageService.progressionState(level, scope == SourceScope.PLAYER ? player : null);
    }

    private WorldAwakenedMutableTriggerState selectProgressTriggerState(ServerLevel level, ServerPlayer player) {
        if (player == null && stageService.progressionOwner(null).kind()
                == WorldAwakenedProgressionOwner.Kind.SERVER) {
            return WorldAwakenedWorldProgressionSavedData.get(level);
        }
        return player == null ? null : stageService.progressionState(level, player);
    }

    private static Set<Identifier> collectEntityTags(Entity entity) {
        LinkedHashSet<Identifier> tags = new LinkedHashSet<>();
        entity.getType().builtInRegistryHolder().tags().forEach(tag -> tags.add(tag.location()));
        return Set.copyOf(tags);
    }

    private static String mobCategory(Entity entity) {
        MobCategory category = entity.getType().getCategory();
        return category == null ? "misc" : category.getName();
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
            if (object.has(key) && object.get(key).isJsonPrimitive()) {
                String value = object.get(key).getAsString();
                if (!value.isBlank()) {
                    return Optional.of(value);
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Integer> readInt(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isNumber()) {
                return Optional.of(object.get(key).getAsInt());
            }
        }
        return Optional.empty();
    }

    private static List<String> readStringList(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        JsonArray array = object.getAsJsonArray(key);
        for (JsonElement element : array) {
            if (element.isJsonPrimitive() && !element.getAsString().isBlank()) {
                values.add(element.getAsString());
            }
        }
        return List.copyOf(values);
    }

    private static String readMessageText(JsonObject action) {
        if (!action.has("message")) {
            return "";
        }
        JsonElement message = action.get("message");
        if (message.isJsonPrimitive()) {
            return message.getAsString();
        }
        return message.toString();
    }

    private static Identifier parseIdentifier(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        Identifier parsed = Identifier.tryParse(rawValue);
        if (parsed != null) {
            return parsed;
        }
        if (!rawValue.contains(":")) {
            return Identifier.tryParse("worldawakened:" + rawValue);
        }
        return null;
    }

    private record TriggerIndex(WorldAwakenedDatapackSnapshot source, WorldAwakenedTriggerMatcher.Index matcher,
            Map<Identifier, WorldAwakenedTriggerMatcher.Index> recovery,
            Map<Identifier,List<CompiledTriggerAction>> actions, Map<Identifier,Long> cooldowns) {}
    private TriggerIndex compiled;

    public void compileTriggers() {
        index(datapackService.currentSnapshot());
    }

    private synchronized TriggerIndex index(WorldAwakenedDatapackSnapshot snapshot) {
        if (compiled == null || compiled.source() != snapshot) {
            Map<Identifier,List<CompiledTriggerAction>> actions = new java.util.HashMap<>();
            Map<Identifier,Long> cooldowns = new java.util.HashMap<>();
            var rules = snapshot.data().triggerRules().values();
            for (var rule : rules) {
                actions.put(rule.id(), compileActions(rule.actions()));
                cooldowns.put(rule.id(), WorldAwakenedTriggerMatcher.cooldownDurationMillis(rule));
            }
            var matcher = WorldAwakenedTriggerMatcher.compile(rules);
            var groups = new LinkedHashSet<Identifier>();
            actions.forEach((id, list) -> {
                if (list.stream().anyMatch(action -> action.actionPath().equals("record_unlock_condition"))) groups.add(id);
            });
            compiled = new TriggerIndex(snapshot, matcher, matcher.advancementRecovery(groups),
                    Map.copyOf(actions), Map.copyOf(cooldowns));
        }
        return compiled;
    }

    private static List<CompiledTriggerAction> compileActions(List<JsonElement> rawActions) {
        List<CompiledTriggerAction> compiled = new ArrayList<>(rawActions.size());
        for (int index = 0; index < rawActions.size(); index++) {
            JsonElement action = rawActions.get(index);
            if (!action.isJsonObject()) {
                continue;
            }
            JsonObject node = action.getAsJsonObject();
            if (!isNodeEnabled(node)) {
                continue;
            }
            Optional<Identifier> typeOpt = readIdentifier(node, "type");
            if (typeOpt.isEmpty()) {
                continue;
            }
            int priority = readInt(node, "priority").orElse(0);
            String path = typeOpt.get().getPath().toLowerCase(Locale.ROOT);
            JsonObject params = readParametersObject(node);
            Optional<Identifier> resource = switch (path) {
                case "unlock_stage", "lock_stage" -> readIdentifier(params, "stage");
                case "emit_named_event" -> readIdentifier(params, "event");
                case "grant_narrative" -> readIdentifier(params,"narrative");
                case "grant_ascension_offer" -> readIdentifier(params, "offer");
                default -> Optional.empty();
            };
            compiled.add(new CompiledTriggerAction(typeOpt.get(), path, resource,
                    readString(params, "counter"), readInt(params, "amount").orElse(1),
                    readString(params, "group_token").orElse(""), readString(params, "condition_token").orElse(""),
                    readStringList(params, "condition_tokens"), "any".equalsIgnoreCase(readString(params, "mode").orElse("all")),
                    readMessageText(params), priority, index));
        }
        compiled.sort(ACTION_PRIORITY_ORDER);
        return List.copyOf(compiled);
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

    private static WorldAwakenedTriggerRunResult sum(WorldAwakenedTriggerRunResult first, WorldAwakenedTriggerRunResult second) {
        String trace = "none".equals(first.traceId()) ? second.traceId()
                : ("none".equals(second.traceId()) ? first.traceId() : first.traceId() + "," + second.traceId());
        return new WorldAwakenedTriggerRunResult(
                trace,
                first.evaluatedRules() + second.evaluatedRules(),
                first.matchedRules() + second.matchedRules(),
                first.executedRules() + second.executedRules(),
                first.stageUnlocks() + second.stageUnlocks(),
                first.stageLocks() + second.stageLocks(),
                first.emittedEvents() + second.emittedEvents(),
                first.counterUpdates() + second.counterUpdates(),
                first.evaluatedGenericRules() + second.evaluatedGenericRules(),
                first.matchedGenericRules() + second.matchedGenericRules(),
                first.executedGenericRules() + second.executedGenericRules(),
                first.genericRuleStageUnlocks() + second.genericRuleStageUnlocks(),
                first.genericRuleStageLocks() + second.genericRuleStageLocks());
    }

    private record TriggerEventContext(
            Identifier triggerType,
            ServerLevel level,
            ServerPlayer player,
            Entity entity,
            Identifier dimensionId,
            Optional<Identifier> advancementId,
            Optional<Identifier> entityId,
            Set<Identifier> entityTags,
            boolean bossFlagMapMatch,
            Optional<Identifier> manualTriggerId,
            Optional<Identifier> targetId) {
    }

    private record StageSnapshots(Set<Identifier> worldStageSnapshot, Set<Identifier> playerStageSnapshot) {
    }

    private record TriggerStateSnapshots(
            WorldAwakenedTriggerStateSnapshot worldSnapshot,
            WorldAwakenedTriggerStateSnapshot playerSnapshot) {
    }

    private record EntityContext(
            Identifier entityId,
            Set<Identifier> entityTags,
            String mobCategory) implements WorldAwakenedEntityContextView {
    }

    private record CompiledTriggerAction(
            Identifier typeId,
            String actionPath,
            Optional<Identifier> resource,
            Optional<String> counter,
            int amount,
            String groupToken,
            String conditionToken,
            List<String> conditionTokens,
            boolean any,
            String message,
            int priority,
            int authoredIndex) {
    }
}
