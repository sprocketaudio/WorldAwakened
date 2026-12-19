package net.sprocketgames.worldawakened.network;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

/** Ownership only. Names continue to use vanilla entity data and WA provenance stays server-side. */
public record MutationNameplatePayload(int entityId, UUID uuid, boolean mutated) implements CustomPacketPayload {
    public static final Type<MutationNameplatePayload> TYPE = new Type<>(WorldAwakenedConstants.id("mutation_nameplate"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MutationNameplatePayload> CODEC = StreamCodec.of(
            (buffer, payload) -> { buffer.writeVarInt(payload.entityId); buffer.writeUUID(payload.uuid); buffer.writeBoolean(payload.mutated); },
            buffer -> new MutationNameplatePayload(buffer.readVarInt(), buffer.readUUID(), buffer.readBoolean()));
    @Override public Type<MutationNameplatePayload> type() { return TYPE; }
}
