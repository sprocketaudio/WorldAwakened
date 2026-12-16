package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record WorldAwakenedSelectAscensionRewardPayload(
        String offerInstanceId,
        String rewardId,
        String requestId,
        long revision) implements CustomPacketPayload {
    public static final Type<WorldAwakenedSelectAscensionRewardPayload> TYPE = new Type<>(WorldAwakenedConstants.id("select_ascension_reward"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldAwakenedSelectAscensionRewardPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(128),
            WorldAwakenedSelectAscensionRewardPayload::offerInstanceId,
            ByteBufCodecs.STRING_UTF8,
            WorldAwakenedSelectAscensionRewardPayload::rewardId,
            ByteBufCodecs.stringUtf8(128),
            WorldAwakenedSelectAscensionRewardPayload::requestId,
            ByteBufCodecs.LONG,
            WorldAwakenedSelectAscensionRewardPayload::revision,
            WorldAwakenedSelectAscensionRewardPayload::new);

    @Override
    public Type<WorldAwakenedSelectAscensionRewardPayload> type() {
        return TYPE;
    }
}
