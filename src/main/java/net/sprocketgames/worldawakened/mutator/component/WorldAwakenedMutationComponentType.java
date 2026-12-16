package net.sprocketgames.worldawakened.mutator.component;

import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

public record WorldAwakenedMutationComponentType(
        Identifier id,
        boolean allowDuplicates,
        Set<Identifier> incompatibleWith,
        ParameterValidator parameterValidator) {
    @FunctionalInterface
    public interface ParameterValidator {
        Optional<String> validate(JsonObject parameters);
    }
}
