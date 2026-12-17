package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record ClaimInspection(String key, WorldAwakenedOpenAscensionOfferPayload display) implements CustomPacketPayload {
    static final Type<ClaimInspection> TYPE = new Type<>(WorldAwakenedConstants.id("claim_inspection"));
    static final StreamCodec<RegistryFriendlyByteBuf,ClaimInspection> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(512),ClaimInspection::key,
            WorldAwakenedOpenAscensionOfferPayload.STREAM_CODEC,ClaimInspection::display,ClaimInspection::new);
    @Override public Type<ClaimInspection> type() { return TYPE; }

    public record Request(String key) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(WorldAwakenedConstants.id("inspect_claim"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC =
                ByteBufCodecs.stringUtf8(512).map(Request::new,Request::key).cast();
        @Override public Type<Request> type() { return TYPE; }
    }
}
