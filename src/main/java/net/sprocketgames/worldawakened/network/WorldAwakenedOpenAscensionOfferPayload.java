package net.sprocketgames.worldawakened.network;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

/** Immutable display data. The client never receives reward definitions, weights or eligibility rules. */
public record WorldAwakenedOpenAscensionOfferPayload(
        String instanceId,
        Component titleText,
        Component descriptionText,
        String theme,
        String globalTheme,
        List<Choice> choices,
        long revision) implements CustomPacketPayload {
    public static final Type<WorldAwakenedOpenAscensionOfferPayload> TYPE =
            new Type<>(WorldAwakenedConstants.id("open_ascension_offer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldAwakenedOpenAscensionOfferPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedOpenAscensionOfferPayload::instanceId,
                    ComponentSerialization.STREAM_CODEC, WorldAwakenedOpenAscensionOfferPayload::titleText,
                    ComponentSerialization.STREAM_CODEC, WorldAwakenedOpenAscensionOfferPayload::descriptionText,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedOpenAscensionOfferPayload::theme,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedOpenAscensionOfferPayload::globalTheme,
                    Choice.STREAM_CODEC.apply(ByteBufCodecs.list()), WorldAwakenedOpenAscensionOfferPayload::choices,
                    ByteBufCodecs.LONG, WorldAwakenedOpenAscensionOfferPayload::revision,
                    WorldAwakenedOpenAscensionOfferPayload::new);

    public WorldAwakenedOpenAscensionOfferPayload {
        choices = List.copyOf(choices);
    }

    /** Operator preview has no server-issued revision. */
    public WorldAwakenedOpenAscensionOfferPayload(String instanceId, String title, String description,
            String theme, String globalTheme, List<Choice> choices) {
        this(instanceId, Component.literal(title), Component.literal(description), theme, globalTheme, choices, 0L);
    }

    public String title() { return titleText.getString(); }
    public String description() { return descriptionText.getString(); }

    @Override
    public Type<WorldAwakenedOpenAscensionOfferPayload> type() {
        return TYPE;
    }

    public record Choice(String id, Component nameText, Component descriptionText, String icon,
            String rarityId, Component rarityText, int rarityColor, List<Effect> effects) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Choice> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Choice::id,
                ComponentSerialization.STREAM_CODEC, Choice::nameText,
                ComponentSerialization.STREAM_CODEC, Choice::descriptionText,
                ByteBufCodecs.STRING_UTF8, Choice::icon,
                ByteBufCodecs.STRING_UTF8, Choice::rarityId,
                ComponentSerialization.STREAM_CODEC, Choice::rarityText,
                ByteBufCodecs.INT, Choice::rarityColor,
                Effect.STREAM_CODEC.apply(ByteBufCodecs.list()), Choice::effects,
                Choice::new);

        public Choice {
            effects = List.copyOf(effects);
        }

        public Choice(String id, String name, String description, String icon, String rarityId,
                String rarityLabel, int rarityColor, List<Effect> effects) {
            this(id, Component.literal(name), Component.literal(description), icon, rarityId,
                    Component.literal(rarityLabel), rarityColor, effects);
        }

        public String name() { return nameText.getString(); }
        public String description() { return descriptionText.getString(); }
        public String rarityLabel() { return rarityText.getString(); }
    }

    public record Effect(String key, String value, int polarity) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Effect> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Effect::key,
                ByteBufCodecs.STRING_UTF8, Effect::value,
                ByteBufCodecs.VAR_INT, Effect::polarity,
                Effect::new);

        public Component text() {
            return value.isEmpty() ? Component.translatable(key) : Component.translatable(key, value);
        }
    }
}
