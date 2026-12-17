package net.sprocketgames.worldawakened.ascension.component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationCombatState;

public final class WorldAwakenedAscensionComponentRegistry {
    private static final Map<Identifier, WorldAwakenedAscensionComponentType> TYPES = new LinkedHashMap<>();

    static {
        register(type("attribute_modifier", true, true, Set.of(),
                net.sprocketgames.worldawakened.ascension.AscensionAttribute::validate));
        register(type("max_health_bonus", WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("armor_bonus", WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("armor_toughness_bonus", WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("attack_damage_bonus", WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("movement_speed_bonus", true, WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("knockback_resistance_bonus", WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("luck_bonus", WorldAwakenedAscensionComponentRegistry::requireAmount));
        register(type("fire_resistance_passive"));
        register(type("fall_damage_reduction", positiveAmount(1)));
        register(type("debuff_resistance", positiveAmount(1)));
        register(type("damage_type_resistance", WorldAwakenedAscensionComponentRegistry::requireDamageType));
        register(type("healing_efficiency_bonus", positiveAmount(10)));
        register(type("extra_revival_buffer", positiveAmount(20)));
        register(type("step_height_bonus", positiveAmount(4)));
        register(type("sprint_efficiency", positiveAmount(1)));
        register(type("jump_bonus", positiveAmount(1)));
        register(type("water_mobility_bonus", positiveAmount(1)));
        register(type("night_vision_passive", true));
        register(type("hostile_wall_sense"));
        register(type("loot_detection"));
        register(type("crit_bonus", positiveAmount(1)));
        register(type("attack_reach_bonus", positiveAmount(6)));
        register(type("on_hit_effect_passive", WorldAwakenedAscensionComponentRegistry::requireEffect));
        register(type("life_steal_minor", positiveAmount(1)));
        register(type("xp_gain_bonus", positiveAmount(10)));
        register(type("loot_quality_bonus", positiveAmount(1)));
        register(type("invasion_reward_bonus", positiveAmount(1)));
        register(type("mutation_resistance_bonus", positiveAmount(1)));
        register(type("elite_detection"));
    }

    private WorldAwakenedAscensionComponentRegistry() {
    }

    public static Optional<WorldAwakenedAscensionComponentType> lookup(Identifier id) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id));
        }
    }

    public static Set<Identifier> registeredIds() {
        synchronized (TYPES) {
            return Set.copyOf(TYPES.keySet());
        }
    }

    public static RegistrationResult register(WorldAwakenedAscensionComponentType componentType) {
        Objects.requireNonNull(componentType, "componentType");
        Objects.requireNonNull(componentType.id(), "componentType.id");
        Objects.requireNonNull(componentType.parameterValidator(), "componentType.parameterValidator");
        synchronized (TYPES) {
            if (TYPES.containsKey(componentType.id())) {
                return RegistrationResult.ALREADY_REGISTERED;
            }
            TYPES.put(componentType.id(), componentType);
            return RegistrationResult.REGISTERED;
        }
    }

    private static WorldAwakenedAscensionComponentType type(String path) {
        return type(path, false, false, Set.of(), WorldAwakenedAscensionComponentRegistry::noParameters);
    }

    private static WorldAwakenedAscensionComponentType type(String path, boolean suppressibleIndividually) {
        return type(path, false, suppressibleIndividually, Set.of(), WorldAwakenedAscensionComponentRegistry::noParameters);
    }

    private static WorldAwakenedAscensionComponentType type(
            String path,
            WorldAwakenedAscensionComponentType.ParameterValidator validator) {
        return type(path, false, false, Set.of(), validator);
    }

    private static WorldAwakenedAscensionComponentType type(
            String path,
            boolean suppressibleIndividually,
            WorldAwakenedAscensionComponentType.ParameterValidator validator) {
        return type(path, false, suppressibleIndividually, Set.of(), validator);
    }

    private static WorldAwakenedAscensionComponentType type(
            String path,
            boolean allowDuplicates,
            boolean suppressibleIndividually,
            Set<Identifier> incompatibleWith,
            WorldAwakenedAscensionComponentType.ParameterValidator validator) {
        return new WorldAwakenedAscensionComponentType(
                id(path),
                allowDuplicates,
                suppressibleIndividually,
                Set.copyOf(incompatibleWith),
                validator);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("worldawakened", path);
    }

    private static Optional<String> noParameters(JsonObject parameters) {
        return parameters.size() == 0 ? Optional.empty() : Optional.of("this passive takes no parameters");
    }

    private static Optional<String> requireAmount(JsonObject parameters) {
        if (!parameters.has("amount") || !parameters.get("amount").isJsonPrimitive()
                || !parameters.getAsJsonPrimitive("amount").isNumber()
                || !Double.isFinite(parameters.get("amount").getAsDouble())) {
            return Optional.of("parameters.amount must be a finite number");
        }
        return Optional.empty();
    }

    private static WorldAwakenedAscensionComponentType.ParameterValidator positiveAmount(double maximum) {
        return parameters -> {
            Optional<String> error = requireAmount(parameters);
            if (error.isPresent()) return error;
            double amount = parameters.get("amount").getAsDouble();
            return amount > 0 && amount <= maximum ? Optional.empty()
                    : Optional.of("parameters.amount must be > 0 and <= " + maximum);
        };
    }

    private static boolean validId(JsonObject parameters, String key, boolean allowTag) {
        if (!parameters.has(key) || !parameters.get(key).isJsonPrimitive()
                || !parameters.getAsJsonPrimitive(key).isString()) return false;
        String value = parameters.get(key).getAsString();
        if (allowTag && value.startsWith("#")) value = value.substring(1);
        Identifier parsed = Identifier.tryParse(value);
        return parsed != null && value.indexOf(':') > 0 && !parsed.getPath().isEmpty();
    }

    private static Optional<String> requireDamageType(JsonObject parameters) {
        if (!validId(parameters, "damage_type", true)) {
            return Optional.of("parameters.damage_type must be a namespaced damage type or #tag");
        }
        return parameters.has("amount") ? positiveAmount(1).validate(parameters) : Optional.empty();
    }

    private static Optional<String> requireEffect(JsonObject parameters) {
        if (!Set.of("effect", "duration_ticks", "amplifier", "chance").containsAll(parameters.keySet())) {
            return Optional.of("on_hit_effect_passive accepts only effect, duration_ticks, amplifier and chance");
        }
        if (!validId(parameters, "effect", false)) {
            return Optional.of("parameters.effect must be a namespaced mob effect ID");
        }
        var parsed = WorldAwakenedMutationCombatState.parseOnHitEffect(parameters);
        if (parsed.isEmpty() || parsed.get().chance() <= 0) {
            return Optional.of("duration_ticks must be 1..12000, amplifier 0..255, and chance > 0 and <= 1");
        }
        var effect = BuiltInRegistries.MOB_EFFECT.getOptional(parsed.get().effectId());
        if (effect.isEmpty()) return Optional.of("parameters.effect must reference a registered mob effect");
        if (effect.get().isInstantenous() && parsed.get().amplifier() > 8) {
            return Optional.of("instant effects require amplifier <= 8 to avoid unsafe scaling");
        }
        return Optional.empty();
    }

    public enum RegistrationResult {
        REGISTERED,
        ALREADY_REGISTERED
    }
}
