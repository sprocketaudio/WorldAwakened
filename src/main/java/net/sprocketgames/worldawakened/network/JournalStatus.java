package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record JournalStatus(String theme, int unread, int pending, boolean clearBanners, int stories, String next, int delay) implements CustomPacketPayload {
    public static final Type<JournalStatus> TYPE = new Type<>(WorldAwakenedConstants.id("journal_status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalStatus> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), JournalStatus::theme,
            ByteBufCodecs.VAR_INT, JournalStatus::unread,
            ByteBufCodecs.VAR_INT, JournalStatus::pending,
            ByteBufCodecs.BOOL, JournalStatus::clearBanners,
            ByteBufCodecs.VAR_INT, JournalStatus::stories,
            ByteBufCodecs.stringUtf8(256), JournalStatus::next,
            ByteBufCodecs.VAR_INT, JournalStatus::delay,
            JournalStatus::new);

    @Override public Type<JournalStatus> type() { return TYPE; }
}
