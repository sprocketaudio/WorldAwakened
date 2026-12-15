package net.sprocketgames.worldawakened.generation;

import com.google.gson.JsonObject;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Fully resolved, persistable selected effect. Parameters are copied at generation time. */
public record WorldAwakenedGeneratedEffect(
        ResourceLocation configuredEffectId,
        ResourceLocation effectType,
        JsonObject parameters,
        int power,
        Optional<String> nameDescriptor) {
    public WorldAwakenedGeneratedEffect {
        parameters = parameters == null ? new JsonObject() : parameters.deepCopy();
        nameDescriptor = nameDescriptor == null ? Optional.empty() : nameDescriptor;
    }

    public WorldAwakenedGeneratedEffect(ResourceLocation configuredEffectId, ResourceLocation effectType,
            JsonObject parameters, int power) {
        this(configuredEffectId, effectType, parameters, power, Optional.empty());
    }
}
