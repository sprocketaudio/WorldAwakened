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

/** Server projection. Claims carry personal lookup keys, never a selection revision. */
public record JourneyPayload(
        String theme,
        String journalTitle,
        int pending,
        long token,
        List<Component> current,
        List<Claim> claimed,
        List<Bonus> bonuses, Sections sections) implements CustomPacketPayload {
    public record Claim(String key,Component name) {
        static final StreamCodec<RegistryFriendlyByteBuf,Claim> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(512),Claim::key,ComponentSerialization.STREAM_CODEC,Claim::name,Claim::new);
    }
    public record Bonus(Component text,Component hint) {
        static final StreamCodec<RegistryFriendlyByteBuf,Bonus> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC,Bonus::text,ComponentSerialization.STREAM_CODEC,Bonus::hint,Bonus::new);
    }
    public record Sections(List<NarrativeEntry> stories,boolean recap,boolean unreadChapters,boolean currentUnread,boolean bestiary,List<NarrativeEntry> discoveries) {
        static final StreamCodec<RegistryFriendlyByteBuf,Sections> CODEC=StreamCodec.composite(
                NarrativeEntry.CODEC.apply(ByteBufCodecs.list(512)), Sections::stories,
                ByteBufCodecs.BOOL, Sections::recap, ByteBufCodecs.BOOL, Sections::unreadChapters,
                ByteBufCodecs.BOOL, Sections::currentUnread, ByteBufCodecs.BOOL, Sections::bestiary,
                NarrativeEntry.CODEC.apply(ByteBufCodecs.list(512)), Sections::discoveries, Sections::new);
    }
    public static final Type<JourneyPayload> TYPE = new Type<>(WorldAwakenedConstants.id("journey"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JourneyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), JourneyPayload::theme,
            ByteBufCodecs.stringUtf8(WorldAwakenedEditorSettings.MAX_JOURNAL_TITLE), JourneyPayload::journalTitle,
            ByteBufCodecs.VAR_INT, JourneyPayload::pending,
            ByteBufCodecs.VAR_LONG, JourneyPayload::token,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(2)), JourneyPayload::current,
            Claim.CODEC.apply(ByteBufCodecs.list(512)), JourneyPayload::claimed,
            Bonus.CODEC.apply(ByteBufCodecs.list(512)), JourneyPayload::bonuses,
            Sections.CODEC, JourneyPayload::sections,
            JourneyPayload::new);

    @Override public Type<JourneyPayload> type() { return TYPE; }
}
