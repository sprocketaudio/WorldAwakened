package net.sprocketgames.worldawakened.ascension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice;

/** Presentation only. Never read by eligibility, effect reconciliation or choice validation. */
public record ClaimSnapshot(Component title, Component narrative, String theme, Choice choice) {
    public static final Codec<ClaimSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.fieldOf("title").forGetter(ClaimSnapshot::title),
            ComponentSerialization.CODEC.fieldOf("narrative").forGetter(ClaimSnapshot::narrative),
            Codec.STRING.fieldOf("theme").forGetter(ClaimSnapshot::theme),
            Choice.CODEC.fieldOf("choice").forGetter(ClaimSnapshot::choice)
    ).apply(i,ClaimSnapshot::new));

    static ClaimSnapshot capture(AscensionOfferDefinition offer, Choice choice) {
        if (offer == null) return new ClaimSnapshot(Component.empty(),
                Component.translatable("worldawakened.journal.history_missing"), "", choice);
        return new ClaimSnapshot(AscensionPresentation.component(offer.displayName(),""),
                offer.description().map(v -> AscensionPresentation.component(v,"")).orElse(Component.empty()),
                offer.theme().map(Object::toString).orElse(""),choice);
    }

    public WorldAwakenedOpenAscensionOfferPayload display(String global) {
        return new WorldAwakenedOpenAscensionOfferPayload("",title,narrative,theme,global,List.of(choice),0);
    }
}
