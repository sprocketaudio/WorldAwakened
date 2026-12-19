package net.sprocketgames.worldawakened.network;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record FlaringEdgePayload(List<Vec3> points) implements CustomPacketPayload {
    public static final int SAMPLE_COUNT = 32;
    public static final Type<FlaringEdgePayload> TYPE = new Type<>(WorldAwakenedConstants.id("flaring_edge"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FlaringEdgePayload> CODEC = StreamCodec.composite(
            Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(SAMPLE_COUNT)), FlaringEdgePayload::points,
            FlaringEdgePayload::new);

    public FlaringEdgePayload {
        points = List.copyOf(points);
    }

    @Override
    public Type<FlaringEdgePayload> type() {
        return TYPE;
    }
}
