package net.sprocketgames.worldawakened.data.load;

import java.util.function.Consumer;

import com.google.gson.JsonObject;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition;
import net.sprocketgames.worldawakened.data.definition.WorldAwakenedDataDefinition;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;

/** Resolve data-driven IDs against the registry and tag view for this reload. */
final class ComponentReferences {
    private ComponentReferences() {}

    static void validate(ICondition.IContext registries, WorldAwakenedDataDefinition definition, Consumer<String> error) {
        if (definition instanceof AscensionRewardDefinition reward) {
            reward.components().stream().filter(c -> c.enabled())
                    .forEach(c -> check(registries, c.type(), c.parameters(), error));
        } else if (definition instanceof MobMutatorDefinition mutation) {
            mutation.components().stream().filter(c -> c.enabled())
                    .forEach(c -> check(registries, c.type(), c.parameters(), error));
        } else if (definition instanceof ConfiguredEffectDefinition effect) {
            check(registries, effect.effectType(), effect.parameters(), error);
        }
    }

    static void check(ICondition.IContext registries, Identifier type, JsonObject params, Consumer<String> error) {
        if (!type.getNamespace().equals("worldawakened")) return;
        switch (type.getPath()) {
            case "damage_type_resistance" -> {
                String key = string(params, "damage_type");
                if (key == null) return; // Parameter validator reports missing or malformed fields.
                boolean tag = key.startsWith("#");
                Identifier id = Identifier.tryParse(tag ? key.substring(1) : key);
                if (id == null) return;
                boolean valid = tag ? !registries.getTag(TagKey.create(Registries.DAMAGE_TYPE, id)).isEmpty()
                        : registries.registries().get(ResourceKey.create(Registries.DAMAGE_TYPE, id)).isPresent();
                if (!valid) error.accept(type + " references an unknown or empty damage type or tag " + key);
            }
            case "reinforcement_summon", "death_spawn" -> {
                String key = string(params, "entity_tag");
                if (key == null) return;
                Identifier id = Identifier.tryParse(key.startsWith("#") ? key.substring(1) : key);
                if (id != null && registries.getTag(TagKey.create(Registries.ENTITY_TYPE, id)).isEmpty()) {
                    error.accept(type + " references an unknown or empty entity tag " + key);
                }
            }
            default -> {}
        }
    }

    private static String string(JsonObject params, String key) {
        return params.has(key) && params.get(key).isJsonPrimitive() ? params.get(key).getAsString() : null;
    }
}
