package net.sprocketgames.worldawakened.rarity;

import java.util.Optional;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.sprocketgames.worldawakened.mutator.WorldAwakenedGlowStyleState;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedVisualParticleEmitters;

/** Parsed, bounded presentation-only data owned by a completed generated mutation rarity. */
public record WorldAwakenedRarityAppearance(
        Optional<Integer> nameColorRgb,
        Optional<String> label,
        Optional<WorldAwakenedGlowStyleState.GlowStyleDefinition> glowStyle,
        Optional<WorldAwakenedVisualParticleEmitters.EmitterDefinition> effectParticles,
        Optional<WorldAwakenedVisualParticleEmitters.EmitterDefinition> ambientParticles) {
    private static final Pattern HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");

    public static WorldAwakenedRarityAppearance from(JsonObject appearance) {
        JsonObject source = appearance == null ? new JsonObject() : appearance;
        Optional<Integer> nameColor = readColor(source, "name_color");
        Optional<String> label = readString(source, "label");
        Optional<WorldAwakenedGlowStyleState.GlowStyleDefinition> glow = readObject(source, "glow_style")
                .flatMap(WorldAwakenedGlowStyleState::fromParameters);
        Optional<WorldAwakenedVisualParticleEmitters.EmitterDefinition> effectParticles = readObject(source, "effect_particles")
                .flatMap(WorldAwakenedVisualParticleEmitters::parseEffectParticles);
        Optional<WorldAwakenedVisualParticleEmitters.EmitterDefinition> ambientParticles = readObject(source, "ambient_particles")
                .flatMap(WorldAwakenedVisualParticleEmitters::parseAmbientParticles);
        return new WorldAwakenedRarityAppearance(nameColor, label, glow, effectParticles, ambientParticles);
    }

    public static Optional<String> validate(JsonObject appearance) {
        if (appearance == null) return Optional.empty();
        for (String key : appearance.keySet()) {
            if (!key.equals("name_color") && !key.equals("label") && !key.equals("glow_style")
                    && !key.equals("effect_particles") && !key.equals("ambient_particles")) {
                return Optional.of("appearance." + key + " is not supported");
            }
        }
        if (appearance.has("name_color") && readColor(appearance, "name_color").isEmpty()) {
            return Optional.of("appearance.name_color must match #RRGGBB");
        }
        if (appearance.has("label") && (readString(appearance, "label").isEmpty()
                || readString(appearance, "label").get().length() > 32)) {
            return Optional.of("appearance.label must contain 1 to 32 characters");
        }
        Optional<String> glowError = validateObject(appearance, "glow_style", WorldAwakenedGlowStyleState::validateParameters);
        if (glowError.isPresent()) return glowError;
        Optional<String> effectError = validateObject(appearance, "effect_particles", WorldAwakenedVisualParticleEmitters::validateEffectParticles);
        if (effectError.isPresent()) return effectError;
        return validateObject(appearance, "ambient_particles", WorldAwakenedVisualParticleEmitters::validateAmbientParticles);
    }

    private static Optional<String> validateObject(JsonObject root, String key,
            java.util.function.Function<JsonObject, Optional<String>> validator) {
        if (!root.has(key)) return Optional.empty();
        Optional<JsonObject> value = readObject(root, key);
        if (value.isEmpty()) return Optional.of("appearance." + key + " must be an object");
        return validator.apply(value.get()).map(error -> "appearance." + key + ": " + error);
    }

    private static Optional<JsonObject> readObject(JsonObject root, String key) {
        if (!root.has(key) || !root.get(key).isJsonObject()) return Optional.empty();
        return Optional.of(root.getAsJsonObject(key));
    }

    private static Optional<String> readString(JsonObject root, String key) {
        if (!root.has(key) || !root.get(key).isJsonPrimitive()
                || !root.getAsJsonPrimitive(key).isString()) return Optional.empty();
        String value = root.get(key).getAsString().trim();
        return value.isEmpty() ? Optional.empty() : Optional.of(value);
    }

    private static Optional<Integer> readColor(JsonObject root, String key) {
        if (!root.has(key) || !root.get(key).isJsonPrimitive()
                || !root.getAsJsonPrimitive(key).isString()) return Optional.empty();
        String value = root.get(key).getAsString();
        if (!HEX.matcher(value).matches()) return Optional.empty();
        return Optional.of(Integer.parseInt(value.substring(1), 16));
    }
}
