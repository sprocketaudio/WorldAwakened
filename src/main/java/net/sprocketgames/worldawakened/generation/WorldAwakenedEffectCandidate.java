package net.sprocketgames.worldawakened.generation;

import java.util.Set;
import java.util.Optional;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

/** Reload-compiled authoring input used by the shared generator. */
public record WorldAwakenedEffectCandidate(
        Identifier id,
        Identifier effectType,
        JsonObject parameters,
        int power,
        Optional<String> nameDescriptor,
        int selectionWeight,
        boolean allowRepeat,
        Set<Identifier> excludes) {
    public WorldAwakenedEffectCandidate {
        excludes = Set.copyOf(excludes);
        nameDescriptor = nameDescriptor == null ? Optional.empty() : nameDescriptor;
    }

    WorldAwakenedGeneratedEffect resolve() {
        return new WorldAwakenedGeneratedEffect(id, effectType, parameters.deepCopy(), Math.max(0, power), nameDescriptor);
    }

    public WorldAwakenedEffectCandidate(Identifier id, Identifier effectType, JsonObject parameters,
            int power, int selectionWeight, boolean allowRepeat, Set<Identifier> excludes) {
        this(id, effectType, parameters, power, Optional.empty(), selectionWeight, allowRepeat, excludes);
    }
}
