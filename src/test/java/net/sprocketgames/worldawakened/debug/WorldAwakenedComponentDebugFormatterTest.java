package net.sprocketgames.worldawakened.debug;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.Identifier;

class WorldAwakenedComponentDebugFormatterTest {
    @Test
    void formatsMutationWithComponentList() {
        String output = WorldAwakenedComponentDebugFormatter.formatAppliedMutation(
                Identifier.fromNamespaceAndPath("testpack", "summoner_juggernaut"),
                List.of(
                        Identifier.fromNamespaceAndPath("worldawakened", "reinforcement_summon"),
                        Identifier.fromNamespaceAndPath("worldawakened", "max_health_multiplier"),
                        Identifier.fromNamespaceAndPath("worldawakened", "armor_bonus")));

        assertTrue(output.contains("Applied Mutation: testpack:summoner_juggernaut"));
        assertTrue(output.contains("Components: worldawakened:reinforcement_summon, worldawakened:max_health_multiplier, worldawakened:armor_bonus"));
    }

    @Test
    void formatsAscensionRewardWithComponentList() {
        String output = WorldAwakenedComponentDebugFormatter.formatChosenAscensionReward(
                Identifier.fromNamespaceAndPath("testpack", "unyielding_hunter"),
                List.of(
                        Identifier.fromNamespaceAndPath("worldawakened", "hostile_wall_sense"),
                        Identifier.fromNamespaceAndPath("worldawakened", "debuff_resistance"),
                        Identifier.fromNamespaceAndPath("worldawakened", "attack_damage_bonus")));

        assertTrue(output.contains("Chosen Ascension Reward: testpack:unyielding_hunter"));
        assertTrue(output.contains("Components: worldawakened:hostile_wall_sense, worldawakened:debuff_resistance, worldawakened:attack_damage_bonus"));
    }
}
