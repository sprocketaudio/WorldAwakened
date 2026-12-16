package net.sprocketgames.worldawakened.ascension;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferMode;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.definition.WorldAwakenedDataDefinition;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;
import net.sprocketgames.worldawakened.generation.EffectGenerationPoolDefinition;
import net.sprocketgames.worldawakened.generation.WorldAwakenedEffectScope;
import net.sprocketgames.worldawakened.generation.WorldAwakenedGenerationMode;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;
import net.sprocketgames.worldawakened.rarity.WorldAwakenedRarityResolver;

/**
 * Projects the operator's local draft into display data. No player, campaign, networking
 * or saved offer instance participates. Randomised examples use a stable, preview-only seed.
 */
public final class AscensionPreview {
    private AscensionPreview() {
    }

    public static Optional<WorldAwakenedOpenAscensionOfferPayload> configured(
            JsonObject draft, JsonArray rewards, JsonArray effects, JsonArray pools, JsonArray rarities,
            int descriptorLimit, String theme, String globalTheme) {
        var decoded = AscensionOfferDefinition.CODEC.parse(JsonOps.INSTANCE, draft).result();
        if (decoded.isEmpty()) return Optional.empty();
        AscensionOfferDefinition offer = decoded.get();
        var tiers = definitions(rarities, RarityDefinition.CODEC);
        String seed = "preview_" + Integer.toUnsignedString(offer.id().toString().hashCode(), 16);
        List<AscensionRewardDefinition> candidates;
        EffectGenerationPoolDefinition pool = offer.effectGenerationPool()
                .map(id -> definitions(pools, EffectGenerationPoolDefinition.CODEC).get(id)).orElse(null);
        if (pool != null && pool.enabled() && pool.scope() == WorldAwakenedEffectScope.ASCENSION
                && (pool.mode() == WorldAwakenedGenerationMode.GENERATED
                || (pool.mode() == WorldAwakenedGenerationMode.MIXED
                && WorldAwakenedAscensionService.chooseGeneratedSource(pool, seed)))) {
            var generated = WorldAwakenedAscensionService.generateChoices(pool,
                    definitions(effects, ConfiguredEffectDefinition.CODEC), tiers, seed,
                    offer.choiceCount(), descriptorLimit);
            candidates = generated.resolvedChoices().stream()
                    .map(WorldAwakenedAscensionOfferRuntime.ResolvedChoice::definition).toList();
        } else {
            var available = definitions(rewards, AscensionRewardDefinition.CODEC);
            var eligible = WorldAwakenedAscensionService.resolveOfferPool(offer, available);
            candidates = offer.offerMode() == AscensionOfferMode.EXPLICIT_LIST
                    ? eligible.stream().limit(Math.max(1, offer.choiceCount())).toList()
                    : WorldAwakenedAscensionService.weightedSample(eligible, offer.choiceCount(), seed)
                            .stream().map(available::get).toList();
        }
        if (candidates.isEmpty()) return Optional.empty();
        return Optional.of(new WorldAwakenedOpenAscensionOfferPayload("preview",
                AscensionPresentation.component(offer.displayName(), ""),
                offer.description().map(value -> AscensionPresentation.component(value, "")).orElse(Component.empty()),
                theme, globalTheme, candidates.stream().map(reward -> AscensionPresentation.choice(reward, tiers)).toList(), 0L));
    }

    private static <T extends WorldAwakenedDataDefinition> Map<Identifier, T> definitions(
            JsonArray array, Codec<T> codec) {
        Map<Identifier, T> result = new LinkedHashMap<>();
        for (JsonElement element : array) {
            codec.parse(JsonOps.INSTANCE, element).result().ifPresent(value -> result.put(value.id(), value));
        }
        return result;
    }

    // Decorative examples only. They never join the campaign or player reward registries.
    private record Sample(String key, String item, String effect, double amount) {}

    private static final List<Sample> SAMPLES = List.of(
            new Sample("heart", "golden_apple", "max_health_bonus", 2),
            new Sample("stride", "feather", "movement_speed_bonus", 0.01),
            new Sample("shell", "turtle_scute", "armor_bonus", 1),
            new Sample("star", "amethyst_shard", "luck_bonus", 0.5),
            new Sample("ember", "magma_cream", "fire_resistance_passive", 0));

    public static int sampleCount() {
        return SAMPLES.size();
    }

    public static WorldAwakenedOpenAscensionOfferPayload samples(
            int count, JsonArray rarities, String theme, String globalTheme) {
        var tiers = definitions(rarities, RarityDefinition.CODEC);
        var ordered = WorldAwakenedRarityResolver.ordered(tiers).stream().filter(RarityDefinition::enabled).toList();
        List<Choice> choices = new ArrayList<>();
        int size = Math.clamp(count, 1, sampleCount());
        for (int index = 0; index < size; index++) {
            Sample sample = SAMPLES.get(index);
            JsonObject definition = new JsonObject();
            definition.addProperty("id", WorldAwakenedConstants.id("preview/" + sample.key()).toString());
            String key = "worldawakened.ascension.preview." + sample.key();
            definition.add("display_name", translation(key));
            definition.add("description", translation(key + ".desc"));
            JsonObject icon = new JsonObject();
            icon.addProperty("item", "minecraft:" + sample.item());
            definition.add("icon", icon);
            if (!ordered.isEmpty()) {
                int tier = size == 1 ? 0 : index * (ordered.size() - 1) / (size - 1);
                definition.addProperty("rarity", ordered.get(tier).id().toString());
            }
            JsonArray components = new JsonArray();
            JsonObject component = new JsonObject();
            component.addProperty("type", WorldAwakenedConstants.id(sample.effect()).toString());
            JsonObject parameters = new JsonObject();
            if (sample.amount() != 0) parameters.addProperty("amount", sample.amount());
            component.add("parameters", parameters);
            components.add(component);
            definition.add("components", components);
            choices.add(AscensionPresentation.choice(
                    AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, definition).getOrThrow(), tiers));
        }
        return new WorldAwakenedOpenAscensionOfferPayload("preview",
                Component.translatable("worldawakened.ascension.preview.title"),
                Component.translatable("worldawakened.ascension.preview.description"),
                theme, globalTheme, choices, 0L);
    }

    private static JsonObject translation(String key) {
        JsonObject value = new JsonObject();
        value.addProperty("translate", key);
        return value;
    }
}
