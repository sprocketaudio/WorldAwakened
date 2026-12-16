package net.sprocketgames.worldawakened.ascension.component;

import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

public record WorldAwakenedAscensionComponentType(
        Identifier id,
        boolean allowDuplicates,
        boolean suppressibleIndividually,
        Set<Identifier> incompatibleWith,
        ParameterValidator parameterValidator) {
    @FunctionalInterface
    public interface ParameterValidator {
        Optional<String> validate(JsonObject parameters);
    }
}
