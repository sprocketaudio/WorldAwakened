package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record JournalAck(long token) implements CustomPacketPayload {
    public static final Type<JournalAck> TYPE = new Type<>(WorldAwakenedConstants.id("journal_ack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalAck> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, JournalAck::token,
            JournalAck::new);

    @Override public Type<JournalAck> type() { return TYPE; }
}
