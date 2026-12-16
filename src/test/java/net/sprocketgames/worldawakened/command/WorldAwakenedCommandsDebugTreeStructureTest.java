package net.sprocketgames.worldawakened.command;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;

import net.minecraft.commands.CommandSourceStack;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService;
import net.sprocketgames.worldawakened.compat.WorldAwakenedCompatibilityService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.difficulty.WorldAwakenedEffectiveDifficultyScalarService;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDebugCommandService;
import net.sprocketgames.worldawakened.invasion.WorldAwakenedInvasionService;
import net.sprocketgames.worldawakened.loot.WorldAwakenedLootService;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutatorService;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;

class WorldAwakenedCommandsDebugTreeStructureTest {
    @Test
    void buildLootTreeIncludesEvaluateAndForceTopLevelBranches() {
        WorldAwakenedDatapackService datapackService = mock(WorldAwakenedDatapackService.class);
        when(datapackService.currentSnapshot()).thenReturn(WorldAwakenedDatapackSnapshot.empty());
        WorldAwakenedLootService lootService = mock(WorldAwakenedLootService.class);

        LiteralArgumentBuilder<CommandSourceStack> lootTree = invokeBuildLootTree(datapackService, lootService);
        Set<String> topLevelChildren = lootTree.build().getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(topLevelChildren.contains("evaluate"), "Expected /wa loot evaluate");
        assertTrue(topLevelChildren.contains("force_profile"), "Expected /wa loot force_profile");

        @SuppressWarnings("unchecked")
        ArgumentCommandNode<CommandSourceStack, String> evaluateTargetTypeNode =
                (ArgumentCommandNode<CommandSourceStack, String>) lootTree.build().getChild("evaluate").getChild("target_type");
        assertTrue(evaluateTargetTypeNode.getCustomSuggestions() != null, "Expected /wa loot evaluate <target_type> suggestions");

        CommandNode<CommandSourceStack> forceProfileNode = lootTree.build().getChild("force_profile");
        @SuppressWarnings("unchecked")
        ArgumentCommandNode<CommandSourceStack, ?> profileIdNode =
                (ArgumentCommandNode<CommandSourceStack, ?>) forceProfileNode.getChild("profile_id");
        assertTrue(profileIdNode.getCustomSuggestions() != null, "Expected /wa loot force_profile <profile_id> suggestions");
    }

    @Test
    void buildInvasionTreeIncludesStartStopInspectBranches() {
        WorldAwakenedDatapackService datapackService = mock(WorldAwakenedDatapackService.class);
        when(datapackService.currentSnapshot()).thenReturn(WorldAwakenedDatapackSnapshot.empty());
        WorldAwakenedInvasionService invasionService = mock(WorldAwakenedInvasionService.class);
        when(invasionService.loadedProfileIds()).thenReturn(List.of());

        LiteralArgumentBuilder<CommandSourceStack> invasionTree = invokeBuildInvasionTree(datapackService, invasionService);
        Set<String> topLevelChildren = invasionTree.build().getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(topLevelChildren.contains("start"), "Expected /wa invasion start");
        assertTrue(topLevelChildren.contains("stop"), "Expected /wa invasion stop");
        assertTrue(topLevelChildren.contains("inspect"), "Expected /wa invasion inspect");

        CommandNode<CommandSourceStack> startNode = invasionTree.build().getChild("start");
        @SuppressWarnings("unchecked")
        ArgumentCommandNode<CommandSourceStack, ?> profileIdNode =
                (ArgumentCommandNode<CommandSourceStack, ?>) startNode.getChild("profile_id");
        assertTrue(profileIdNode.getCustomSuggestions() != null, "Expected /wa invasion start <profile_id> suggestions");
    }

    @Test
    void buildDebugTreeIncludesMutatorSpawnAndInvasionTopLevelBranches() {
        WorldAwakenedDatapackService datapackService = mock(WorldAwakenedDatapackService.class);
        when(datapackService.currentSnapshot()).thenReturn(WorldAwakenedDatapackSnapshot.empty());

        WorldAwakenedStageService stageService = mock(WorldAwakenedStageService.class);
        WorldAwakenedAscensionService ascensionService = mock(WorldAwakenedAscensionService.class);
        WorldAwakenedMutatorService mutatorService = mock(WorldAwakenedMutatorService.class);
        when(mutatorService.pressureSnapshotIds()).thenReturn(List.of(7L, 8L));
        WorldAwakenedLootService lootService = mock(WorldAwakenedLootService.class);
        WorldAwakenedInvasionService invasionService = mock(WorldAwakenedInvasionService.class);
        when(invasionService.loadedProfileIds()).thenReturn(List.of());
        WorldAwakenedCompatibilityService compatibilityService = mock(WorldAwakenedCompatibilityService.class);
        when(compatibilityService.integrationIds()).thenReturn(List.of());
        when(compatibilityService.scalarProviderKeys()).thenReturn(List.of("apotheosis_world_tier"));
        WorldAwakenedEffectiveDifficultyScalarService difficultyScalarService = new WorldAwakenedEffectiveDifficultyScalarService();
        WorldAwakenedDebugCommandService debugCommandService =
                new WorldAwakenedDebugCommandService(stageService, ascensionService);

        LiteralArgumentBuilder<CommandSourceStack> debugTree = invokeBuildDebugTree(
                datapackService,
                stageService,
                ascensionService,
                mutatorService,
                lootService,
                invasionService,
                difficultyScalarService,
                compatibilityService,
                debugCommandService);

        Set<String> topLevelChildren = debugTree.build().getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());

        assertTrue(topLevelChildren.contains("perf"), "Expected /wa debug perf");
        assertTrue(debugTree.build().getChild("perf").getChild("reset") != null);
        assertTrue(topLevelChildren.contains("clear"), "Expected /wa debug clear");
        assertTrue(topLevelChildren.contains("reset"), "Expected /wa debug reset");
        assertTrue(topLevelChildren.contains("mutators"), "Expected /wa debug mutators");
        assertTrue(topLevelChildren.contains("spawn"), "Expected /wa debug spawn");
        assertTrue(topLevelChildren.contains("loot"), "Expected /wa debug loot");
        assertTrue(topLevelChildren.contains("invasion"), "Expected /wa debug invasion");
        assertTrue(topLevelChildren.contains("difficulty"), "Expected /wa debug difficulty");
        assertTrue(topLevelChildren.contains("pressure"), "Expected /wa debug pressure");
        assertTrue(topLevelChildren.contains("compat"), "Expected /wa debug compat");
        assertTrue(topLevelChildren.contains("scalar"), "Expected /wa debug scalar");

        CommandNode<CommandSourceStack> lootNode = debugTree.build().getChild("loot");
        Set<String> lootChildren = lootNode.getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(lootChildren.contains("evaluate"), "Expected /wa debug loot evaluate");
        assertTrue(lootChildren.contains("force_profile"), "Expected /wa debug loot force_profile");

        CommandNode<CommandSourceStack> pressureNode = debugTree.build().getChild("pressure");
        Set<String> pressureChildren = pressureNode.getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(pressureChildren.contains("evaluate"), "Expected /wa debug pressure evaluate");
        assertTrue(pressureChildren.contains("last"), "Expected /wa debug pressure last");
        assertTrue(pressureChildren.contains("replay"), "Expected /wa debug pressure replay");

        CommandNode<CommandSourceStack> replayNode = pressureNode.getChild("replay");
        @SuppressWarnings("unchecked")
        ArgumentCommandNode<CommandSourceStack, Long> idNode =
                (ArgumentCommandNode<CommandSourceStack, Long>) replayNode.getChild("id");
        assertTrue(idNode.getCustomSuggestions() != null, "Expected /wa debug pressure replay <id> to provide suggestions");

        CommandNode<CommandSourceStack> invasionNode = debugTree.build().getChild("invasion");
        Set<String> invasionChildren = invasionNode.getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(invasionChildren.contains("evaluate"), "Expected /wa debug invasion evaluate");
        CommandNode<CommandSourceStack> invasionEvaluateNode = invasionNode.getChild("evaluate");
        @SuppressWarnings("unchecked")
        ArgumentCommandNode<CommandSourceStack, ?> invasionProfileNode =
                (ArgumentCommandNode<CommandSourceStack, ?>) invasionEvaluateNode.getChild("profile_id");
        assertTrue(invasionProfileNode.getCustomSuggestions() != null, "Expected /wa debug invasion evaluate <profile_id> suggestions");

        CommandNode<CommandSourceStack> compatNode = debugTree.build().getChild("compat");
        Set<String> compatChildren = compatNode.getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(compatChildren.contains("evaluate"), "Expected /wa debug compat evaluate");

        CommandNode<CommandSourceStack> scalarNode = debugTree.build().getChild("scalar");
        Set<String> scalarChildren = scalarNode.getChildren().stream()
                .map(CommandNode::getName)
                .collect(Collectors.toSet());
        assertTrue(scalarChildren.contains("provider"), "Expected /wa debug scalar provider");
    }

    @SuppressWarnings("unchecked")
    private static LiteralArgumentBuilder<CommandSourceStack> invokeBuildInvasionTree(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedInvasionService invasionService) {
        try {
            Method method = WorldAwakenedCommands.class.getDeclaredMethod(
                    "buildInvasionTree",
                    WorldAwakenedDatapackService.class,
                    WorldAwakenedInvasionService.class);
            method.setAccessible(true);
            return (LiteralArgumentBuilder<CommandSourceStack>) method.invoke(
                    null,
                    datapackService,
                    invasionService);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to invoke buildInvasionTree", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static LiteralArgumentBuilder<CommandSourceStack> invokeBuildLootTree(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedLootService lootService) {
        try {
            Method method = WorldAwakenedCommands.class.getDeclaredMethod(
                    "buildLootTree",
                    WorldAwakenedDatapackService.class,
                    WorldAwakenedLootService.class);
            method.setAccessible(true);
            return (LiteralArgumentBuilder<CommandSourceStack>) method.invoke(
                    null,
                    datapackService,
                    lootService);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to invoke buildLootTree", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static LiteralArgumentBuilder<CommandSourceStack> invokeBuildDebugTree(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService,
            WorldAwakenedAscensionService ascensionService,
            WorldAwakenedMutatorService mutatorService,
            WorldAwakenedLootService lootService,
            WorldAwakenedInvasionService invasionService,
            WorldAwakenedEffectiveDifficultyScalarService difficultyScalarService,
            WorldAwakenedCompatibilityService compatibilityService,
            WorldAwakenedDebugCommandService debugCommandService) {
        try {
            Method method = WorldAwakenedCommands.class.getDeclaredMethod(
                    "buildDebugTree",
                    net.sprocketgames.worldawakened.rules.WorldAwakenedRuleService.class,
                    WorldAwakenedDatapackService.class,
                    WorldAwakenedStageService.class,
                    WorldAwakenedAscensionService.class,
                    WorldAwakenedMutatorService.class,
                    WorldAwakenedLootService.class,
                    WorldAwakenedInvasionService.class,
                    WorldAwakenedEffectiveDifficultyScalarService.class,
                    WorldAwakenedCompatibilityService.class,
                    WorldAwakenedDebugCommandService.class);
            method.setAccessible(true);
            return (LiteralArgumentBuilder<CommandSourceStack>) method.invoke(
                    null,
                    mock(net.sprocketgames.worldawakened.rules.WorldAwakenedRuleService.class),
                    datapackService,
                    stageService,
                    ascensionService,
                    mutatorService,
                    lootService,
                    invasionService,
                    difficultyScalarService,
                    compatibilityService,
                    debugCommandService);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to invoke buildDebugTree", exception);
        }
    }
}
