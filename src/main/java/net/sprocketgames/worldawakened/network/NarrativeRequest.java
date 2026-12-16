package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record NarrativeRequest(String id, String operation, long token) implements CustomPacketPayload {
    public static final Type<NarrativeRequest> TYPE = new Type<>(WorldAwakenedConstants.id("narrative_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NarrativeRequest> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), NarrativeRequest::id,
            ByteBufCodecs.stringUtf8(12), NarrativeRequest::operation,
            ByteBufCodecs.VAR_LONG, NarrativeRequest::token,
            NarrativeRequest::new);

    @Override public Type<NarrativeRequest> type() { return TYPE; }
}
