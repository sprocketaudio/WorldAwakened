package net.sprocketgames.worldawakened.ascension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentRegistry;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationCombatState;
import net.sprocketgames.worldawakened.data.definition.AscensionComponentDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Effect;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;
import net.sprocketgames.worldawakened.rarity.WorldAwakenedRarityAppearance;

/** Pure projection of a resolved reward, shared by the real offer and the operator preview. */
public final class AscensionPresentation {
    private static final String EFFECT = "worldawakened.ascension.effect.";

    private AscensionPresentation() {
    }

    public static Choice choice(AscensionRewardDefinition reward, Map<Identifier, RarityDefinition> rarities) {
        String raw = reward.rarity().orElse("").trim();
        if (raw.isEmpty()) return choice(reward, "", "", -1);
        RarityDefinition definition = rarity(reward.id(), raw, rarities);
        if (definition == null) return choice(reward, raw, readable(raw), -1);
        var appearance = WorldAwakenedRarityAppearance.from(definition.appearance());
        Component label = appearance.label().<Component>map(Component::literal)
                .orElseGet(() -> component(definition.displayName(), readable(raw)));
        return choice(reward, definition.id().toString(), label, appearance.nameColorRgb().orElse(-1));
    }

    private static RarityDefinition rarity(Identifier rewardId, String raw, Map<Identifier, RarityDefinition> rarities) {
        Identifier id = Identifier.tryParse(raw);
        if (id == null || id.getPath().isEmpty()) return null;
        if (raw.contains(":")) {
            RarityDefinition exact = rarities.get(id);
            return exact != null && exact.enabled() ? exact : null;
        }
        // Authored short labels, including the bundled Standard choices, are relative to the reward.
        for (Identifier relative : List.of(Identifier.fromNamespaceAndPath(rewardId.getNamespace(), raw),
                Identifier.fromNamespaceAndPath(rewardId.getNamespace(), "defaults/" + raw),
                WorldAwakenedConstants.id("defaults/" + raw))) {
            RarityDefinition definition = rarities.get(relative);
            if (definition != null && definition.enabled()) return definition;
        }
        return null;
    }

    public static Choice choice(AscensionRewardDefinition reward, String rarityId, String rarityLabel, int rarityColor) {
        return choice(reward, rarityId, Component.literal(rarityLabel), rarityColor);
    }

    private static Choice choice(AscensionRewardDefinition reward, String rarityId, Component rarityLabel, int rarityColor) {
        List<Effect> effects = reward.components().stream()
                .filter(AscensionComponentDefinition::enabled)
                .map(AscensionPresentation::effect)
                .toList();
        return new Choice(reward.id().toString(), component(reward.displayName(), readable(reward.id().getPath())),
                reward.description().map(value -> component(value, "")).orElse(Component.empty()),
                reward.icon().flatMap(AscensionPresentation::icon).orElse(""), rarityId, rarityLabel, rarityColor, effects,
                reward.presentation().flavourText().map(value -> component(value, "")).orElse(Component.empty()));
    }

    /** Match the resolved runtime values, including the default for typed resistance. */
    static Effect effect(AscensionComponentDefinition component) {
        String type = component.type().getPath().toLowerCase(Locale.ROOT);
        var parameters = component.parameters();
        if (!WorldAwakenedAscensionRewardEffects.hasLiveRuntimeHandler(component.type())
                || WorldAwakenedAscensionComponentRegistry.lookup(component.type()).orElseThrow()
                        .parameterValidator().validate(parameters).isPresent()) {
            return new Effect(EFFECT + "inactive", "", 0);
        }
        if (component.type().equals(AscensionAttribute.TYPE))
            return AscensionAttribute.read(parameters).summary(BigDecimal.valueOf(parameters.get("amount").getAsDouble()));
        if (type.equals("on_hit_effect_passive")) {
            var hit = WorldAwakenedMutationCombatState.parseOnHitEffect(parameters).orElseThrow();
            String chance = hit.chance() < 1 ? percent(hit.chance()) + " " : "";
            String power = hit.amplifier() == 0 ? "" : " " + (hit.amplifier() + 1);
            boolean instant = BuiltInRegistries.MOB_EFFECT
                    .getOptional(hit.effectId()).orElseThrow().isInstantenous();
            String duration = instant ? "" : " (" + decimal(hit.durationTicks() / 20.0) + "s)";
            return new Effect(EFFECT + type, chance + readable(hit.effectId().getPath()) + power + duration, 1);
        }
        if (type.equals("damage_type_resistance")) {
            double ratio = parameters.has("amount") ? parameters.get("amount").getAsDouble()
                    : AscensionPassiveState.DEFAULT_DAMAGE_RESISTANCE;
            String name = readable(parameters.get("damage_type").getAsString());
            return new Effect(EFFECT + type, "+" + percent(ratio) + " " + name, 1);
        }
        if (!parameters.has("amount")) return new Effect(EFFECT + type, "", 1);
        double amount = parameters.get("amount").getAsDouble();
        return amount(type,amount);
    }

    static Effect amount(String type,double amount) {
        amount=java.math.BigDecimal.valueOf(amount).setScale(10,java.math.RoundingMode.HALF_UP).doubleValue();
        boolean ratio = switch (type) {
            case "knockback_resistance_bonus", "fall_damage_reduction", "debuff_resistance",
                    "healing_efficiency_bonus", "sprint_efficiency", "water_mobility_bonus", "crit_bonus",
                    "life_steal_minor", "xp_gain_bonus", "loot_quality_bonus", "invasion_reward_bonus",
                    "mutation_resistance_bonus" -> true;
            default -> false;
        };
        return new Effect(EFFECT + type, (amount > 0 ? "+" : "") + (ratio ? percent(amount) : decimal(amount)),
                Double.compare(amount, 0));
    }

    private static String percent(double amount) {
        return BigDecimal.valueOf(amount).movePointRight(2).stripTrailingZeros().toPlainString() + "%";
    }

    private static String decimal(double amount) {
        return BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString();
    }

    /** Validate the reference only. Client resource packs own texture availability. */
    public static Optional<String> icon(JsonElement icon) {
        if (icon == null || icon.isJsonNull()) return Optional.empty();
        boolean texture;
        JsonElement value;
        if (icon.isJsonObject()) {
            JsonObject object = icon.getAsJsonObject();
            texture = object.has("texture");
            value = object.get(texture ? "texture" : "item");
        } else {
            value = icon;
            texture = icon.isJsonPrimitive() && icon.getAsString().endsWith(".png");
        }
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            return Optional.empty();
        }
        String raw = value.getAsString().trim();
        Identifier id = Identifier.tryParse(raw);
        if (id == null || id.getPath().isBlank() || id.getPath().contains("..") || id.getPath().startsWith("/")) {
            return Optional.empty();
        }
        return Optional.of((texture ? "texture:" : "item:") + id);
    }

    public static Component component(JsonElement element, String fallback) {
        return component(element, fallback, 0);
    }

    // Preserve translations and arguments until the client renders the offer. Never pass through
    // click actions, selectors, hover data or arbitrary commands from an authored display field.
    private static MutableComponent component(JsonElement element, String fallback, int depth) {
        if (element == null || element.isJsonNull() || depth > 8) return Component.literal(fallback);
        if (element.isJsonPrimitive()) {
            String value = element.getAsString();
            return Component.literal(value.isBlank() ? fallback : value);
        }
        if (element.isJsonArray()) {
            MutableComponent line = Component.empty();
            for (JsonElement part : element.getAsJsonArray()) line.append(component(part, "", depth + 1));
            return line;
        }
        JsonObject object = element.getAsJsonObject();
        MutableComponent line;
        if (object.has("translate") && object.get("translate").isJsonPrimitive()) {
            String key = object.get("translate").getAsString();
            String alternate = object.has("fallback") && object.get("fallback").isJsonPrimitive()
                    ? object.get("fallback").getAsString() : fallback;
            Object[] arguments = object.has("with") && object.get("with").isJsonArray()
                    ? object.getAsJsonArray("with").asList().stream().map(arg -> component(arg, "", depth + 1)).toArray()
                    : new Object[0];
            line = Component.translatableWithFallback(key, alternate, arguments);
        } else {
            line = component(object.get("text"), fallback, depth + 1);
        }
        var style = line.getStyle();
        for (String key : List.of("italic","bold","underlined","strikethrough","obfuscated")) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive() || !object.getAsJsonPrimitive(key).isBoolean()) continue;
            boolean flag = object.get(key).getAsBoolean();
            style = switch (key) {
                case "italic" -> style.withItalic(flag);
                case "bold" -> style.withBold(flag);
                case "underlined" -> style.withUnderlined(flag);
                case "strikethrough" -> style.withStrikethrough(flag);
                default -> style.withObfuscated(flag);
            };
        }
        if (object.has("color") && object.get("color").isJsonPrimitive()) {
            var color = net.minecraft.network.chat.TextColor.parseColor(object.get("color").getAsString()).result();
            if (color.isPresent()) style = style.withColor(color.get());
        }
        line.setStyle(style);
        if (object.has("extra") && object.get("extra").isJsonArray()) {
            for (JsonElement part : object.getAsJsonArray("extra")) line.append(component(part, "", depth + 1));
        }
        return line;
    }

    static String readable(String id) {
        int start = Math.max(id.lastIndexOf('/'), id.lastIndexOf(':')) + 1;
        String label = id.substring(start).replace('_', ' ').replace('-', ' ').trim();
        if (label.isEmpty()) return "";
        return Character.toUpperCase(label.charAt(0)) + label.substring(1);
    }
}
