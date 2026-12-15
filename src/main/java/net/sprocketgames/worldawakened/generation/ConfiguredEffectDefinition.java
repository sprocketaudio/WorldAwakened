package net.sprocketgames.worldawakened.generation;

import java.util.List;
import java.util.Optional;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;
import net.sprocketgames.worldawakened.data.codec.WorldAwakenedJsonCodecs;
import net.sprocketgames.worldawakened.data.definition.WorldAwakenedDataDefinition;

/**
 * A reusable, authored instance of an existing runtime-backed component.
 * Power classifies a completed combination; selection weight only controls frequency.
 */
public record ConfiguredEffectDefinition(
        int schemaVersion,
        ResourceLocation id,
        boolean enabled,
        WorldAwakenedEffectScope scope,
        ResourceLocation effectType,
        JsonObject parameters,
        int power,
        Optional<String> nameDescriptor,
        Optional<String> description,
        int selectionWeight,
        boolean allowRepeat,
        List<ResourceLocation> excludes) implements WorldAwakenedDataDefinition {
    public static final Codec<ConfiguredEffectDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("schema_version", 1).forGetter(ConfiguredEffectDefinition::schemaVersion),
            WorldAwakenedJsonCodecs.RESOURCE_LOCATION.fieldOf("id").forGetter(ConfiguredEffectDefinition::id),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ConfiguredEffectDefinition::enabled),
            WorldAwakenedEffectScope.CODEC.fieldOf("scope").forGetter(ConfiguredEffectDefinition::scope),
            WorldAwakenedJsonCodecs.RESOURCE_LOCATION.fieldOf("effect_type").forGetter(ConfiguredEffectDefinition::effectType),
            WorldAwakenedJsonCodecs.JSON_OBJECT.optionalFieldOf("parameters", new JsonObject())
                    .forGetter(ConfiguredEffectDefinition::parameters),
            Codec.INT.optionalFieldOf("power", 0).forGetter(ConfiguredEffectDefinition::power),
            Codec.STRING.optionalFieldOf("name_descriptor").forGetter(ConfiguredEffectDefinition::nameDescriptor),
            Codec.STRING.optionalFieldOf("description").forGetter(ConfiguredEffectDefinition::description),
            Codec.INT.optionalFieldOf("selection_weight", 1).forGetter(ConfiguredEffectDefinition::selectionWeight),
            Codec.BOOL.optionalFieldOf("allow_repeat", false).forGetter(ConfiguredEffectDefinition::allowRepeat),
            WorldAwakenedJsonCodecs.RESOURCE_LOCATION_LIST.optionalFieldOf("excludes", List.of())
                    .forGetter(ConfiguredEffectDefinition::excludes))
            .apply(instance, ConfiguredEffectDefinition::new));

    public ConfiguredEffectDefinition {
        nameDescriptor = nameDescriptor == null ? Optional.empty()
                : nameDescriptor.map(String::trim).filter(value -> !value.isEmpty());
        description = description == null ? Optional.empty()
                : description.map(String::trim).filter(value -> !value.isEmpty());
    }

    /** Convenience constructor retained for authored-effect callers that do not opt into naming. */
    public ConfiguredEffectDefinition(
            int schemaVersion, ResourceLocation id, boolean enabled, WorldAwakenedEffectScope scope,
            ResourceLocation effectType, JsonObject parameters, int power, int selectionWeight,
            boolean allowRepeat, List<ResourceLocation> excludes) {
        this(schemaVersion, id, enabled, scope, effectType, parameters, power, Optional.empty(), Optional.empty(), selectionWeight,
                allowRepeat, excludes);
    }

    /** Convenience constructor for callers that provide a descriptor but no authored description. */
    public ConfiguredEffectDefinition(
            int schemaVersion, ResourceLocation id, boolean enabled, WorldAwakenedEffectScope scope,
            ResourceLocation effectType, JsonObject parameters, int power, Optional<String> nameDescriptor,
            int selectionWeight, boolean allowRepeat, List<ResourceLocation> excludes) {
        this(schemaVersion, id, enabled, scope, effectType, parameters, power, nameDescriptor, Optional.empty(),
                selectionWeight, allowRepeat, excludes);
    }
}
