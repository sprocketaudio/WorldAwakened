package net.sprocketgames.worldawakened.progression.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.definition.SourceScope;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.data.definition.StageUnlockPolicy;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;

class WorldAwakenedTriggerMatcherTest {
    @Test
    void findsUnconsumedPersonalOneShotAdvancementsForLoginReconciliation() {
        TriggerRuleDefinition eligible = triggerRule(
                "testpack:personal_offer",
                10,
                WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED,
                SourceScope.PLAYER,
                List.of(node("{\"type\":\"worldawakened:advancement_completed\",\"parameters\":{\"advancement\":\"minecraft:story/enter_the_nether\"}}")),
                Optional.empty(),
                true);
        TriggerRuleDefinition consumed = triggerRule(
                "testpack:consumed_offer",
                10,
                WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED,
                SourceScope.PLAYER,
                List.of(node("{\"type\":\"worldawakened:advancement_completed\",\"parameters\":{\"advancement\":\"minecraft:end/root\"}}")),
                Optional.empty(),
                true);
        TriggerRuleDefinition repeatable = triggerRule(
                "testpack:repeatable",
                10,
                WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED,
                SourceScope.PLAYER,
                List.of(node("{\"type\":\"worldawakened:advancement_completed\",\"parameters\":{\"advancement\":\"minecraft:story/mine_diamond\"}}")),
                Optional.empty(),
                false);

        var recovery = WorldAwakenedTriggerMatcher.compile(List.of(eligible, consumed, repeatable))
                .advancementRecovery(Set.of());
        var consumedIds = Set.of("testpack:consumed_offer");
        assertTrue(recovery.get(id("minecraft:story/enter_the_nether")).needsRecovery(consumedIds));
        assertEquals(false, recovery.get(id("minecraft:end/root")).needsRecovery(consumedIds));
        assertEquals(false, recovery.containsKey(id("minecraft:story/mine_diamond")));
    }

    @Test
    void newOwnerRecoversOnlyExplicitPersonalMilestonesEvenWithSharedAdvancementTargets() {
        var type = WorldAwakenedTriggerTypes.ADVANCEMENT_COMPLETED;
        var target = id("testpack:machine");
        var condition = node("{\"type\":\"worldawakened:advancement_completed\",\"parameters\":{\"advancement\":\"testpack:machine\"}}");
        var once = triggerRule("testpack:once", 10, type, SourceScope.PLAYER, List.of(condition), Optional.empty(), true);
        var group = triggerRule("testpack:group", 5, type, SourceScope.PLAYER, List.of(condition), Optional.empty(), false);
        var repeat = triggerRule("testpack:repeat", 0, type, SourceScope.PLAYER, List.of(condition), Optional.empty(), false);
        var world = triggerRule("testpack:world", 0, type, SourceScope.WORLD, List.of(condition), Optional.empty(), true);
        var any = triggerRule("testpack:any", 0, type, SourceScope.PLAYER, List.of(), Optional.empty(), true);
        var live = WorldAwakenedTriggerMatcher.compile(List.of(repeat, world, group, once, any));
        var recovery = live.advancementRecovery(Set.of(group.id())).get(target);
        var empty = WorldAwakenedTriggerStateSnapshot.empty();
        var solo = new WorldAwakenedTriggerStateSnapshot(java.util.Map.of(), Set.of(once.id().toString()));
        for (var state : List.of(empty, solo)) {
            var event = context(type, Optional.empty(), true, id("minecraft:overworld"), Optional.of(target),
                    Optional.empty(), Set.of(), false, Optional.empty(), 1000L, Set.of(), Set.of(), empty, state);
            var result = recovery.match(WorldAwakenedStageRegistry.empty(), event);
            assertEquals(state == empty ? List.of(once, group) : List.of(group),
                    result.matchedRules().stream().map(match -> match.rule()).toList());
            assertEquals(state == empty ? 5 : 4, live.match(WorldAwakenedStageRegistry.empty(), event).matchedCount());
        }
    }

    @Test
    void ordersMatchesByPriorityAfterEligibilityChecks() {
        TriggerRuleDefinition lowPriority = triggerRule(
                "testpack:low_priority",
                5,
                WorldAwakenedTriggerTypes.PLAYER_ENTER_DIMENSION,
                SourceScope.PLAYER,
                List.of(
                        node("{\"type\":\"worldawakened:current_dimension\",\"parameters\":{\"dimension\":\"minecraft:the_nether\"}}"),
                        node("{\"type\":\"worldawakened:stage_locked\",\"parameters\":{\"stage\":\"testpack:nether_opened\"}}")),
                Optional.empty(),
                false);
        TriggerRuleDefinition highPriority = triggerRule(
                "testpack:high_priority",
                30,
                WorldAwakenedTriggerTypes.PLAYER_ENTER_DIMENSION,
                SourceScope.PLAYER,
                List.of(
                        node("{\"type\":\"worldawakened:current_dimension\",\"parameters\":{\"dimension\":\"minecraft:the_nether\"}}"),
                        node("{\"type\":\"worldawakened:stage_locked\",\"parameters\":{\"stage\":\"testpack:nether_opened\"}}")),
                Optional.empty(),
                false);

        WorldAwakenedStageRegistry stageRegistry = WorldAwakenedStageRegistry.from(Map.of(
                id("testpack:nether_opened"),
                stage("testpack:nether_opened")));

        WorldAwakenedTriggerMatchResult result = WorldAwakenedTriggerMatcher.match(
                List.of(lowPriority, highPriority),
                stageRegistry,
                context(
                        WorldAwakenedTriggerTypes.PLAYER_ENTER_DIMENSION,
                        Optional.empty(),
                        true,
                        id("minecraft:the_nether"),
                        Optional.empty(),
                        Optional.empty(),
                        Set.of(),
                        false,
                        Optional.empty(),
                        1000L,
                        Set.of(),
                        Set.of(),
                        new WorldAwakenedTriggerStateSnapshot(Map.of(), Set.of()),
                        new WorldAwakenedTriggerStateSnapshot(Map.of(), Set.of())));

        assertEquals(2, result.matchedCount());
        assertEquals(id("testpack:high_priority"), result.matchedRules().get(0).rule().id());
        assertEquals(id("testpack:low_priority"), result.matchedRules().get(1).rule().id());
    }

    @Test
    void rejectsRulesBlockedByCooldownAndOneShot() {
        TriggerRuleDefinition rule = triggerRule(
                "testpack:manual_once",
                10,
                WorldAwakenedTriggerTypes.MANUAL_DEBUG,
                SourceScope.WORLD,
                List.of(),
                Optional.of(node("{\"seconds\":10}")),
                true);

        WorldAwakenedTriggerMatchResult result = WorldAwakenedTriggerMatcher.match(
                List.of(rule),
                WorldAwakenedStageRegistry.empty(),
                context(
                        WorldAwakenedTriggerTypes.MANUAL_DEBUG,
                        Optional.of(rule.id()),
                        false,
                        id("minecraft:overworld"),
                        Optional.empty(),
                        Optional.empty(),
                        Set.of(),
                        false,
                        Optional.of(rule.id()),
                        1000L,
                        Set.of(),
                        Set.of(),
                        new WorldAwakenedTriggerStateSnapshot(Map.of(
                                rule.id().toString(), 1500L), Set.of(rule.id().toString())),
                        WorldAwakenedTriggerStateSnapshot.empty()));

        assertEquals(0, result.matchedCount());
    }

    @Test
    void bossTriggerMatchesExplicitEntityRuleWithoutBossFlagMapHit() {
        TriggerRuleDefinition rule = triggerRule(
                "testpack:dragon_boss",
                0,
                WorldAwakenedTriggerTypes.BOSS_KILLED,
                SourceScope.WORLD,
                List.of(node("{\"type\":\"worldawakened:entity_type\",\"parameters\":{\"entity\":\"minecraft:ender_dragon\"}}")),
                Optional.empty(),
                false);

        WorldAwakenedTriggerMatchResult result = WorldAwakenedTriggerMatcher.match(
                List.of(rule),
                WorldAwakenedStageRegistry.empty(),
                context(
                        WorldAwakenedTriggerTypes.BOSS_KILLED,
                        Optional.empty(),
                        false,
                        id("minecraft:the_end"),
                        Optional.empty(),
                        Optional.of(id("minecraft:ender_dragon")),
                        Set.of(),
                        false,
                        Optional.empty(),
                        1000L,
                        Set.of(),
                        Set.of(),
                        WorldAwakenedTriggerStateSnapshot.empty(),
                        WorldAwakenedTriggerStateSnapshot.empty()));

        assertEquals(1, result.matchedCount());
        assertEquals(rule.id(), result.matchedRules().get(0).rule().id());
    }

    @Test
    void manualTargetingLimitsEvaluationToSelectedRule() {
        TriggerRuleDefinition first = triggerRule(
                "testpack:manual_one",
                20,
                WorldAwakenedTriggerTypes.MANUAL_DEBUG,
                SourceScope.WORLD,
                List.of(),
                Optional.empty(),
                false);
        TriggerRuleDefinition second = triggerRule(
                "testpack:manual_two",
                10,
                WorldAwakenedTriggerTypes.MANUAL_DEBUG,
                SourceScope.WORLD,
                List.of(),
                Optional.empty(),
                false);

        WorldAwakenedTriggerMatchResult result = WorldAwakenedTriggerMatcher.match(
                List.of(first, second),
                WorldAwakenedStageRegistry.empty(),
                context(
                        WorldAwakenedTriggerTypes.MANUAL_DEBUG,
                        Optional.of(second.id()),
                        false,
                        id("minecraft:overworld"),
                        Optional.empty(),
                        Optional.empty(),
                        Set.of(),
                        false,
                        Optional.of(second.id()),
                        1000L,
                        Set.of(),
                        Set.of(),
                        WorldAwakenedTriggerStateSnapshot.empty(),
                        WorldAwakenedTriggerStateSnapshot.empty()));

        assertEquals(1, result.evaluatedRules());
        assertEquals(1, result.matchedCount());
        assertTrue(result.matchedRules().stream().allMatch(match -> match.rule().id().equals(second.id())));
    }

    @Test
    void worldDayMilestoneMatchesOnlyAfterThreshold() {
        TriggerRuleDefinition rule = triggerRule(
                "testpack:day_three",
                0,
                WorldAwakenedTriggerTypes.WORLD_DAY_MILESTONE,
                SourceScope.WORLD,
                List.of(node("{\"type\":\"worldawakened:world_day_gte\",\"parameters\":{\"value\":3}}")),
                Optional.empty(),
                true);

        WorldAwakenedTriggerMatchContext dayTwo = contextWithWorldDay(rule.triggerType(), 2L);
        WorldAwakenedTriggerMatchContext dayThree = contextWithWorldDay(rule.triggerType(), 3L);

        assertEquals(0, WorldAwakenedTriggerMatcher.match(
                List.of(rule), WorldAwakenedStageRegistry.empty(), dayTwo).matchedCount());
        assertEquals(1, WorldAwakenedTriggerMatcher.match(
                List.of(rule), WorldAwakenedStageRegistry.empty(), dayThree).matchedCount());
    }

    @Test
    void recoveryOrdersMilestonesByCompletionIgnoringLaterAlternatives() {
        var requirements = new net.minecraft.advancements.AdvancementRequirements(
                List.of(List.of("first"), List.of("alternative", "second")));
        var progress = org.mockito.Mockito.mock(net.minecraft.advancements.AdvancementProgress.class);
        var start = java.time.Instant.EPOCH;
        org.mockito.Mockito.when(progress.getCriterion("first"))
                .thenReturn(new net.minecraft.advancements.CriterionProgress(start));
        org.mockito.Mockito.when(progress.getCriterion("second"))
                .thenReturn(new net.minecraft.advancements.CriterionProgress(start.plusSeconds(5)));
        org.mockito.Mockito.when(progress.getCriterion("alternative"))
                .thenReturn(new net.minecraft.advancements.CriterionProgress(start.plusSeconds(10)));
        assertEquals(start.plusSeconds(5), WorldAwakenedTriggerService.completionTime(requirements, progress));
    }

    @Test
    void hiddenAdvancementCompletesOnceAcrossMultipleAndAlternativeCriteria() {
        var requirements = new net.minecraft.advancements.AdvancementRequirements(
                List.of(List.of("first"), List.of("second", "other")));
        var progress = new net.minecraft.advancements.AdvancementProgress();
        progress.update(requirements);
        progress.grantProgress("first");
        assertEquals(false, WorldAwakenedTriggerEventHandlers.completedNow(requirements, progress, "first"));
        progress.grantProgress("second");
        assertTrue(WorldAwakenedTriggerEventHandlers.completedNow(requirements, progress, "second"));
        progress.grantProgress("other");
        assertEquals(false, WorldAwakenedTriggerEventHandlers.completedNow(requirements, progress, "other"));
    }

    @Test
    void exactWorkTargetsCannotBeSatisfiedByUnrelatedOrMissingItemsAndBlocks() {
        for (String event : List.of("item_crafted", "block_placed", "block_broken")) {
            Identifier type = id("worldawakened:" + event);
            String field = event.equals("item_crafted") ? "item" : "block";
            var condition = node("""
                    {"type":"worldawakened:%s","parameters":{"%s":"testpack:processor"}}
                    """.formatted(event, field));
            var rule = triggerRule("testpack:target", 0, type, SourceScope.PLAYER, List.of(condition), Optional.empty(), true);
            var index = WorldAwakenedTriggerMatcher.compile(List.of(rule));
            for (var target : List.of(Optional.of(id("testpack:processor")), Optional.of(id("other:processor")), Optional.<Identifier>empty())) {
                var context = new WorldAwakenedTriggerMatchContext(type, Optional.empty(), true, id("minecraft:overworld"),
                        Optional.empty(), Optional.empty(), Set.of(), false, Optional.empty(), 0L, Set.of(), Set.of(),
                        WorldAwakenedTriggerStateSnapshot.empty(), WorldAwakenedTriggerStateSnapshot.empty(), 0L, target);
                assertEquals(target.filter(id("testpack:processor")::equals).isPresent() ? 1 : 0,
                        index.match(WorldAwakenedStageRegistry.empty(), context).matchedCount());
            }
        }
    }

    private static WorldAwakenedTriggerMatchContext contextWithWorldDay(Identifier triggerType, long worldDay) {
        return new WorldAwakenedTriggerMatchContext(
                triggerType,
                Optional.empty(),
                false,
                id("minecraft:overworld"),
                Optional.empty(),
                Optional.empty(),
                Set.of(),
                false,
                Optional.empty(),
                1000L,
                Set.of(),
                Set.of(),
                WorldAwakenedTriggerStateSnapshot.empty(),
                WorldAwakenedTriggerStateSnapshot.empty(),
                worldDay, Optional.empty());
    }

    private static WorldAwakenedTriggerMatchContext context(
            Identifier triggerType,
            Optional<Identifier> targetRuleId,
            boolean hasPlayerContext,
            Identifier dimensionId,
            Optional<Identifier> advancementId,
            Optional<Identifier> entityId,
            Set<Identifier> entityTags,
            boolean bossFlagMapMatch,
            Optional<Identifier> manualTriggerId,
            long nowMillis,
            Set<Identifier> worldStages,
            Set<Identifier> playerStages,
            WorldAwakenedTriggerStateSnapshot worldTriggerState,
            WorldAwakenedTriggerStateSnapshot playerTriggerState) {
        return new WorldAwakenedTriggerMatchContext(
                triggerType,
                targetRuleId,
                hasPlayerContext,
                dimensionId,
                advancementId,
                entityId,
                entityTags,
                bossFlagMapMatch,
                manualTriggerId,
                nowMillis,
                worldStages,
                playerStages,
                worldTriggerState,
                playerTriggerState,
                0L, Optional.empty());
    }

    private static TriggerRuleDefinition triggerRule(
            String id,
            int priority,
            Identifier triggerType,
            SourceScope sourceScope,
            List<JsonElement> conditions,
            Optional<JsonElement> cooldown,
            boolean oneShot) {
        return new TriggerRuleDefinition(
                1,
                id(id),
                true,
                priority,
                triggerType,
                sourceScope,
                conditions,
                List.of(node("{\"type\":\"worldawakened:increment_counter\",\"parameters\":{\"counter\":\"test\"}}")),
                cooldown,
                oneShot);
    }

    private static StageDefinition stage(String id) {
        return new StageDefinition(
                1,
                id(id),
                List.of(),
                JsonParser.parseString("\"" + id + "\""),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                0,
                true,
                true,
                List.of(),
                Optional.empty(),
                Optional.empty(),
                StageUnlockPolicy.CUMULATIVE,
                false);
    }

    private static JsonElement node(String rawJson) {
        return JsonParser.parseString(rawJson);
    }

    private static Identifier id(String id) {
        String[] parts = id.split(":", 2);
        return Identifier.fromNamespaceAndPath(parts[0], parts[1]);
    }
}
