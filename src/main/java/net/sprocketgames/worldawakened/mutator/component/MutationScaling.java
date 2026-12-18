package net.sprocketgames.worldawakened.mutator.component;

import com.google.gson.JsonObject;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public final class MutationScaling {
    private MutationScaling() {}

    public record Variant<T>(Identifier stage, T value) {}

    public static <T> T resolve(T base, List<Variant<T>> variants, Predicate<Identifier> unlocked) {
        for (int i = variants.size() - 1; i >= 0; --i) {
            var variant = variants.get(i);
            if (unlocked.test(variant.stage())) return variant.value();
        }
        return base;
    }

    public static boolean attribute(String type) {
        return switch (type) {
            case "attribute_modifier", "max_health_bonus", "max_health_multiplier", "attack_damage_bonus",
                    "attack_damage_multiplier", "armor_bonus", "armor_multiplier", "armor_toughness_bonus",
                    "movement_speed_bonus", "movement_speed_multiplier", "follow_range_bonus", "target_range_bonus",
                    "knockback_resistance_bonus", "pursuit_speed_boost" -> true;
            default -> false;
        };
    }

    public static JsonObject base(JsonObject p) {
        if (!p.has("stage_overrides")) return p;
        var copy = p.deepCopy();
        copy.remove("stage_overrides");
        return copy;
    }

    public static List<Variant<JsonObject>> variants(JsonObject p) {
        if (!p.has("stage_overrides")) return List.of();
        var base = base(p);
        var result = new ArrayList<Variant<JsonObject>>();
        var seen = new HashSet<Identifier>();
        if (!p.get("stage_overrides").isJsonArray() || p.getAsJsonArray("stage_overrides").isEmpty())
            throw new IllegalArgumentException("Expected a nonempty stage_overrides array");
        for (var element : p.getAsJsonArray("stage_overrides")) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("Expected stage override object");
            var row = element.getAsJsonObject();
            var stage = Identifier.tryParse(string(row, "stage"));
            if (stage == null || !seen.add(stage) || row.size() < 2)
                throw new IllegalArgumentException("Invalid, duplicate or empty stage override: " + stage);
            var value = base.deepCopy();
            for (var key : row.keySet()) {
                if (key.equals("stage")) continue;
                if (!numeric(base, key) || !numeric(row, key))
                    throw new IllegalArgumentException("Override requires a finite numeric base and value for " + key);
                value.add(key, row.get(key));
            }
            result.add(new Variant<>(stage, value));
        }
        return List.copyOf(result);
    }

    private static boolean numeric(JsonObject p, String key) {
        return p.has(key) && p.get(key).isJsonPrimitive() && p.getAsJsonPrimitive(key).isNumber()
                && Double.isFinite(p.get(key).getAsDouble());
    }

    private static String string(JsonObject p, String key) {
        return p.has(key) && p.get(key).isJsonPrimitive() && p.getAsJsonPrimitive(key).isString()
                ? p.get(key).getAsString() : "";
    }

    static Optional<String> generic(JsonObject p) {
        var id = Identifier.tryParse(string(p, "attribute"));
        if (id == null || !BuiltInRegistries.ATTRIBUTE.containsKey(id)) return Optional.of("Unknown attribute: " + id);
        if (!numeric(p, "amount")) return Optional.of("Expected finite amount");
        if (p.has("operation") && !Set.of("add_value", "add_multiplied_base", "add_multiplied_total")
                .contains(string(p, "operation"))) return Optional.of("Invalid attribute operation");
        return Optional.empty();
    }

    static Optional<String> validate(String type, JsonObject p, WorldAwakenedMutationComponentType.ParameterValidator check) {
        try {
            if (p.has("stacking") && (!attribute(type) || !Set.of("add", "highest").contains(string(p, "stacking"))))
                return Optional.of("Expected add or highest on an attribute component");
            for (var key : p.keySet())
                if (p.get(key).isJsonPrimitive() && p.getAsJsonPrimitive(key).isNumber() && !numeric(p, key))
                    return Optional.of("Non-finite " + key);
            var error = check.validate(base(p));
            if (error.isPresent()) return error;
            for (var variant : variants(p)) {
                error = check.validate(variant.value());
                if (error.isPresent()) return Optional.of(variant.stage() + " " + error.get());
            }
            return Optional.empty();
        } catch (IllegalArgumentException ex) {
            return Optional.of("Invalid mutation parameters: " + ex.getMessage());
        }
    }
}
