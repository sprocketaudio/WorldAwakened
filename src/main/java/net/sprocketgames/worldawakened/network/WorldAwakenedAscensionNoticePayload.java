package net.sprocketgames.worldawakened.network;

import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record WorldAwakenedAscensionNoticePayload(
        Component titleText, String theme, String globalTheme, boolean queued) implements CustomPacketPayload {
    public static final Type<WorldAwakenedAscensionNoticePayload> TYPE =
            new Type<>(WorldAwakenedConstants.id("ascension_notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldAwakenedAscensionNoticePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ComponentSerialization.STREAM_CODEC, WorldAwakenedAscensionNoticePayload::titleText,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedAscensionNoticePayload::theme,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedAscensionNoticePayload::globalTheme,
                    ByteBufCodecs.BOOL, WorldAwakenedAscensionNoticePayload::queued,
                    WorldAwakenedAscensionNoticePayload::new);

    public Component message(String availableTranslationKey, String queuedTranslationKey) {
        return Component.translatable(queued ? queuedTranslationKey : availableTranslationKey)
                .append("  ").append(titleText.copy().withStyle(ChatFormatting.AQUA))
                .append("  ").append(Component.translatable("worldawakened.ascension.open").withStyle(Style.EMPTY
                        .withColor(ChatFormatting.GOLD)
                        .withUnderlined(true)
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("worldawakened.ascension.open_hint")))
                        .withClickEvent(new ClickEvent.RunCommand("/wa ascension open"))));
    }

    @Override
    public Type<WorldAwakenedAscensionNoticePayload> type() {
        return TYPE;
    }
}
