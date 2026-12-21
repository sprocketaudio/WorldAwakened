package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

public record ProgressHudPayload(
        String theme,
        String kind,
        String journalTitle,
        Component title,
        Component description,
        long warningMillis,
        long endMillis,
        long phaseDurationMillis, String icon, float progress) implements CustomPacketPayload {
    // A warning snapshot can cross into the active phase before the next server update.
    public double barFraction(long age) {
        if (progress >= 0) return progress;
        boolean warning = age < warningMillis;
        long total = !warning && warningMillis > 0 ? endMillis - warningMillis : phaseDurationMillis;
        return (double)((warning ? warningMillis : endMillis) - age) / Math.max(1, total);
    }
    public ProgressHudPayload(String theme,String kind,String journalTitle,Component title,Component description,
            long warningMillis,long endMillis,long durationMillis) {
        this(theme,kind,journalTitle,title,description,warningMillis,endMillis,durationMillis,"",-1);
    }
    public static final Type<ProgressHudPayload> TYPE = new Type<>(WorldAwakenedConstants.id("progress_hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProgressHudPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), ProgressHudPayload::theme,
            ByteBufCodecs.stringUtf8(256), ProgressHudPayload::kind,
            ByteBufCodecs.stringUtf8(64), ProgressHudPayload::journalTitle,
            ComponentSerialization.STREAM_CODEC, ProgressHudPayload::title,
            ComponentSerialization.STREAM_CODEC, ProgressHudPayload::description,
            ByteBufCodecs.VAR_LONG, ProgressHudPayload::warningMillis,
            ByteBufCodecs.VAR_LONG, ProgressHudPayload::endMillis,
            ByteBufCodecs.VAR_LONG, ProgressHudPayload::phaseDurationMillis,
            ByteBufCodecs.stringUtf8(256), ProgressHudPayload::icon,
            ByteBufCodecs.FLOAT, ProgressHudPayload::progress, ProgressHudPayload::new);

    @Override public Type<ProgressHudPayload> type() { return TYPE; }
}
