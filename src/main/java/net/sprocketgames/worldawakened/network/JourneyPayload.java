package net.sprocketgames.worldawakened.network;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.config.WorldAwakenedEditorSettings;

/** Marker positions use the current name index or -(history index + 1), never stage IDs. */
public record JourneyPayload(
        String theme,
        String journalTitle,
        int pending,
        long token,
        List<Integer> unread,
        List<Component> current,
        List<Component> history,
        List<Component> claimed,
        List<Component> bonuses, Sections sections) implements CustomPacketPayload {
    public record Sections(List<NarrativeEntry> stories,boolean recap,boolean bestiary,List<NarrativeEntry> discoveries) {
        static final StreamCodec<RegistryFriendlyByteBuf,Sections> CODEC=StreamCodec.composite(
                NarrativeEntry.CODEC.apply(ByteBufCodecs.list(512)), Sections::stories,
                ByteBufCodecs.BOOL, Sections::recap, ByteBufCodecs.BOOL, Sections::bestiary,
                NarrativeEntry.CODEC.apply(ByteBufCodecs.list(512)), Sections::discoveries, Sections::new);
    }
    public static final Type<JourneyPayload> TYPE = new Type<>(WorldAwakenedConstants.id("journey"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JourneyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), JourneyPayload::theme,
            ByteBufCodecs.stringUtf8(WorldAwakenedEditorSettings.MAX_JOURNAL_TITLE), JourneyPayload::journalTitle,
            ByteBufCodecs.VAR_INT, JourneyPayload::pending,
            ByteBufCodecs.VAR_LONG, JourneyPayload::token,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(768)), JourneyPayload::unread,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(512)), JourneyPayload::current,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(512)), JourneyPayload::history,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(512)), JourneyPayload::claimed,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(512)), JourneyPayload::bonuses,
            Sections.CODEC, JourneyPayload::sections,
            JourneyPayload::new);

    @Override public Type<JourneyPayload> type() { return TYPE; }
}
