package net.sprocketgames.worldawakened.network;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

/** Absolute server samples also let observers join halfway through an attack. */
public record BarbedVolleyPayload(int entity, List<Vec3> points, List<Vec3> directions) implements CustomPacketPayload {
    public static final Type<BarbedVolleyPayload> TYPE = new Type<>(WorldAwakenedConstants.id("barbed_volley"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BarbedVolleyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BarbedVolleyPayload::entity,
            Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(3)), BarbedVolleyPayload::points,
            Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(3)), BarbedVolleyPayload::directions, BarbedVolleyPayload::new);

    public BarbedVolleyPayload {
        points = List.copyOf(points);
        directions = List.copyOf(directions);
        if (points.size() > 3 || points.size() != directions.size()) throw new IllegalArgumentException("Invalid spike count");
    }
    @Override public Type<BarbedVolleyPayload> type() { return TYPE; }
}
