package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record NarrativePayload(String json, String theme, String mode, long token, int unreadChapters) implements CustomPacketPayload {
    public static final Type<NarrativePayload> TYPE = new Type<>(WorldAwakenedConstants.id("narrative_payload"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NarrativePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(48000), NarrativePayload::json,
            ByteBufCodecs.stringUtf8(256), NarrativePayload::theme,
            ByteBufCodecs.stringUtf8(12), NarrativePayload::mode,
            ByteBufCodecs.VAR_LONG, NarrativePayload::token,
            ByteBufCodecs.VAR_INT, NarrativePayload::unreadChapters,
            NarrativePayload::new);

    @Override public Type<NarrativePayload> type() { return TYPE; }
}
