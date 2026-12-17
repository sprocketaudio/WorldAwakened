package net.sprocketgames.worldawakened.ascension;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Effect;

/** Presentation is independent of the raw amount passed to Minecraft. */
public record AscensionAttribute(Holder<Attribute> attribute, Operation operation, boolean percent, String label) {
    public static final Identifier TYPE = WorldAwakenedConstants.id("attribute_modifier");
    private static final Set<String> FIELDS = Set.of("attribute","operation","amount","format","label");

    public static Optional<String> validate(JsonObject params) {
        for (String key : params.keySet()) {
            if (!FIELDS.contains(key)) return Optional.of("Unknown attribute parameter " + key);
            var value = params.get(key);
            if (!value.isJsonPrimitive() || !(key.equals("amount") ? value.getAsJsonPrimitive().isNumber()
                    : value.getAsJsonPrimitive().isString())) return Optional.of("Invalid " + key);
        }
        if (!params.has("attribute")) return Optional.of("Missing attribute ID");
        String name = params.get("attribute").getAsString();
        Identifier id = Identifier.tryParse(name);
        if (id==null || name.indexOf(':')<=0 || !BuiltInRegistries.ATTRIBUTE.containsKey(id))
            return Optional.of("Unknown attribute " + name + ". Check the ID and installed mods.");
        if (!params.has("amount") || !Double.isFinite(params.get("amount").getAsDouble())
                || params.get("amount").getAsDouble()==0) return Optional.of("Expected finite nonzero amount");
        if (params.has("operation") && !Set.of("add_value","add_multiplied_base","add_multiplied_total")
                .contains(params.get("operation").getAsString())) return Optional.of("Invalid attribute operation");
        if (params.has("format") && !Set.of("flat","percent").contains(params.get("format").getAsString()))
            return Optional.of("Expected flat or percent format");
        if (params.has("label") && !params.get("label").getAsString().matches("[a-zA-Z0-9_.:/-]{1,256}"))
            return Optional.of("Expected a translation key for label");
        return Optional.empty();
    }

    public static AscensionAttribute read(JsonObject params) {
        var attribute = BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(params.get("attribute").getAsString())).orElseThrow();
        var operation = params.has("operation")
                ? Operation.valueOf(params.get("operation").getAsString().toUpperCase(Locale.ROOT)) : Operation.ADD_VALUE;
        boolean percent = params.has("format") ? params.get("format").getAsString().equals("percent")
                : operation!=Operation.ADD_VALUE;
        return new AscensionAttribute(attribute,operation,percent,
                params.has("label") ? params.get("label").getAsString() : "");
    }

    public Effect summary(BigDecimal amount) {
        String number = (amount.signum()>0 ? "+" : "") + (percent ? amount.movePointRight(2) : amount)
                .stripTrailingZeros().toPlainString() + (percent ? "%" : "");
        String fallback = AscensionPresentation.readable(attribute.unwrapKey().orElseThrow().identifier().getPath());
        var name = Component.translatableWithFallback(label.isEmpty() ? attribute.value().getDescriptionId() : label,fallback);
        return new Effect("worldawakened.ascension.attribute."+operation.name().toLowerCase(Locale.ROOT),
                number,amount.signum(),name);
    }

    public BigDecimal combine(BigDecimal a, BigDecimal b) {
        return operation==Operation.ADD_MULTIPLIED_TOTAL
                ? a.add(BigDecimal.ONE).multiply(b.add(BigDecimal.ONE)).subtract(BigDecimal.ONE) : a.add(b);
    }
}
