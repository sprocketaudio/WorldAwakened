package net.sprocketgames.worldawakened.network;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

/** A private, short-lived projection for one reward owner. */
public record DetectionPayload(Identifier dimension, List<Integer> enemies, List<Integer> elites,
                               Optional<BlockPos> loot) implements CustomPacketPayload {
    public static final int LIMIT = 16;
    public static final Type<DetectionPayload> TYPE = new Type<>(WorldAwakenedConstants.id("detection"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DetectionPayload> CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, DetectionPayload::dimension,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(LIMIT)), DetectionPayload::enemies,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(LIMIT)), DetectionPayload::elites,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), DetectionPayload::loot,
            DetectionPayload::new);

    @Override public Type<DetectionPayload> type() { return TYPE; }
}
