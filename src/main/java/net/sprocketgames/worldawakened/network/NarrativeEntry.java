package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.chat.Component;


public record NarrativeEntry(String id, Component name, String state, boolean replay) {
    public static final StreamCodec<RegistryFriendlyByteBuf, NarrativeEntry> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), NarrativeEntry::id,
            net.minecraft.network.chat.ComponentSerialization.STREAM_CODEC, NarrativeEntry::name,
            ByteBufCodecs.stringUtf8(12), NarrativeEntry::state,
            ByteBufCodecs.BOOL, NarrativeEntry::replay,
            NarrativeEntry::new);

}
