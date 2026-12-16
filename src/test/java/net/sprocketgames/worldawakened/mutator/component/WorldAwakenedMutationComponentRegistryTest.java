package net.sprocketgames.worldawakened.mutator.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

class WorldAwakenedMutationComponentRegistryTest {
    @Test
    void supportsAddonRegistrationWithoutReplacingBuiltins() {
        Identifier id = Identifier.parse("testpack:extension_mutation_" + System.nanoTime());
        WorldAwakenedMutationComponentType extension = new WorldAwakenedMutationComponentType(
                id,
                false,
                Set.of(),
                parameters -> Optional.empty());

        WorldAwakenedMutationComponentRegistry.RegistrationResult first = WorldAwakenedMutationComponentRegistry.register(extension);
        WorldAwakenedMutationComponentRegistry.RegistrationResult second = WorldAwakenedMutationComponentRegistry.register(extension);

        assertEquals(WorldAwakenedMutationComponentRegistry.RegistrationResult.REGISTERED, first);
        assertEquals(WorldAwakenedMutationComponentRegistry.RegistrationResult.ALREADY_REGISTERED, second);
        assertTrue(WorldAwakenedMutationComponentRegistry.lookup(id).isPresent());
    }

    @Test
    void validatesLiveCombatComponentBounds() {
        assertTrue(validate("on_hit_effect", effect("minecraft:poison", 100, 0, 1.0D)).isEmpty());
        assertTrue(validate("on_hit_effect", effect("minecraft:not_real", 100, 0, 1.0D)).isPresent());
        assertTrue(validate("life_steal", amount(0.1D)).isEmpty());
        assertTrue(validate("life_steal", amount(1.1D)).isPresent());
        assertTrue(validate("death_explosion", amount(6.0D)).isEmpty());
        assertTrue(validate("death_explosion", amount(9.0D)).isPresent());
    }

    @Test
    void rejectsInvalidCombatAndSummoningParametersBeforeRuntime() {
        for (String key : java.util.List.of("debuff_resistance", "projectile_resistance", "burst_movement",
                "damage_aura", "retaliation_thorns", "projectile_modifier")) {
            assertTrue(validate(key, amount(0.75)).isEmpty(), key);
            assertTrue(validate(key, amount(0)).isPresent(), key);
            assertTrue(validate(key, amount(Double.NaN)).isPresent(), key);
            assertTrue(validate(key, amount(21)).isPresent(), key);
        }
        assertTrue(validate("debuff_resistance", amount(1.01)).isPresent());
        assertTrue(validate("projectile_modifier", amount(2.01)).isPresent());
        assertTrue(validate("burst_movement", amount(2.01)).isPresent());
        for (String key : java.util.List.of("fire_package", "frost_package", "poison_package", "lightning_package",
                "wall_sense", "anti_kite_behavior")) {
            assertTrue(validate(key, new JsonObject()).isEmpty(), key);
            assertTrue(validate(key, amount(1)).isPresent(), key);
        }
        var damage = new JsonObject();
        damage.addProperty("damage_type", "#minecraft:is_fire");
        assertTrue(validate("damage_type_resistance", damage).isEmpty());
        damage.addProperty("damage_type", "fire");
        assertTrue(validate("damage_type_resistance", damage).isPresent());
        var target = new JsonObject();
        target.addProperty("entity", "minecraft:player");
        assertTrue(validate("reinforcement_summon", target).isPresent());
        target.addProperty("entity", "minecraft:zombie");
        assertTrue(validate("reinforcement_summon", target).isEmpty());
        target.addProperty("entity_tag", "#minecraft:raiders");
        assertTrue(validate("death_spawn", target).isPresent());
        target.remove("entity");
        assertTrue(validate("death_spawn", target).isEmpty());
        var cap = new JsonObject();
        cap.addProperty("max", 1.01);
        assertTrue(validate("summon_cap", cap).isPresent());
        cap.addProperty("max", 16);
        assertTrue(validate("summon_cap", cap).isEmpty());
        var cooldown = new JsonObject();
        cooldown.addProperty("seconds", 0.9);
        assertTrue(validate("summon_cooldown", cooldown).isPresent());
        cooldown.addProperty("seconds", 5);
        assertTrue(validate("summon_cooldown", cooldown).isEmpty());
    }

    private static Optional<String> validate(String path, JsonObject parameters) {
        return WorldAwakenedMutationComponentRegistry.lookup(
                        Identifier.fromNamespaceAndPath("worldawakened", path))
                .orElseThrow()
                .parameterValidator()
                .validate(parameters);
    }

    private static JsonObject amount(double value) {
        JsonObject parameters = new JsonObject();
        parameters.addProperty("amount", value);
        return parameters;
    }

    private static JsonObject effect(String id, int durationTicks, int amplifier, double chance) {
        JsonObject parameters = new JsonObject();
        parameters.addProperty("effect", id);
        parameters.addProperty("duration_ticks", durationTicks);
        parameters.addProperty("amplifier", amplifier);
        parameters.addProperty("chance", chance);
        return parameters;
    }
}
