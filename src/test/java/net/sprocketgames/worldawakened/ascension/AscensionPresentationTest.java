package net.sprocketgames.worldawakened.ascension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService.ChooseResult;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService.ChooseStatus;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionNoticePayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionResultPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Effect;
import net.sprocketgames.worldawakened.network.WorldAwakenedSelectAscensionRewardPayload;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;

class AscensionPresentationTest {
    @Test
    void explainsLiveHandlersInTheirActualUnitsWithoutDisabledEntries() {
        var reward = reward("""
                {"id":"demo:gift","display_name":"Gift","components":[
                  {"type":"worldawakened:max_health_bonus","parameters":{"amount":2}},
                  {"type":"worldawakened:movement_speed_bonus","parameters":{"amount":0.01005}},
                  {"type":"worldawakened:attack_damage_bonus","parameters":{"amount":-1.5}},
                  {"type":"worldawakened:armor_bonus","parameters":{"amount":1}},
                  {"type":"worldawakened:armor_toughness_bonus","parameters":{"amount":1.75}},
                  {"type":"worldawakened:luck_bonus","parameters":{"amount":0.5}},
                  {"type":"worldawakened:knockback_resistance_bonus","parameters":{"amount":0.08375}},
                  {"type":"worldawakened:fire_resistance_passive"},
                  {"type":"worldawakened:night_vision_passive"},
                  {"type":"worldawakened:armor_bonus","enabled":false,"parameters":{"amount":42}},
                  {"type":"worldawakened:xp_gain_bonus","parameters":{"amount":0.3}},
                  {"type":"worldawakened:damage_type_resistance","parameters":{"damage_type":"minecraft:lava"}},
                  {"type":"worldawakened:hostile_wall_sense"},
                  {"type":"worldawakened:step_height_bonus","parameters":{"amount":0.45}},
                  {"type":"worldawakened:xp_gain_bonus","parameters":{"amount":30}}
                ]}
                """);
        var card = AscensionPresentation.choice(reward, Map.of());
        assertEquals(List.of("+2", "+0.01005", "-1.5", "+1", "+1.75", "+0.5", "+8.375%", "", "", "+30%", "+25% Lava", "", "+0.45", ""),
                card.effects().stream().map(Effect::value).toList());
        assertEquals(List.of(1, 1, -1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0),
                card.effects().stream().map(Effect::polarity).toList());
        assertTrue(card.effects().get(7).key().endsWith(".fire_resistance_passive"));
        assertTrue(card.effects().get(8).key().endsWith(".night_vision_passive"));
        assertTrue(card.effects().getLast().key().endsWith(".inactive"));
        assertEquals("", card.icon());
        assertEquals("", card.rarityLabel());
        assertEquals(-1, card.rarityColor());
    }

    @Test
    void shortLabelsAndExplicitRarityIdsUseDataDefinedAppearance() {
        var rarity = new RarityDefinition(1, Identifier.parse("demo:defaults/moonlit"), true,
                new JsonPrimitive("Moonlit"), 19,
                JsonParser.parseString("""
                        {"name_color":"#123ABC","label":"Silver"}
                        """).getAsJsonObject());
        for (String raw : List.of("moonlit", "demo:defaults/moonlit")) {
            var reward = reward("""
                    {"id":"demo:gift","display_name":"Gift","rarity":"%s","components":[]}
                    """.formatted(raw));
            var card = AscensionPresentation.choice(reward, Map.of(rarity.id(), rarity));
            assertEquals("demo:defaults/moonlit", card.rarityId());
            assertEquals("Silver", card.rarityLabel());
            assertEquals(0x123ABC, card.rarityColor());
            assertEquals("Moonlit", AscensionPresentation.choice(reward, Map.of()).rarityLabel());
        }
    }

    @Test
    void optionalItemsAndTexturesAreReferencesOnlyAndMalformedIconsFallBack() {
        assertEquals("item:minecraft:apple", AscensionPresentation.icon(
                JsonParser.parseString("""
                        {"item":"minecraft:apple"}
                        """)).orElseThrow());
        assertEquals("texture:demo:textures/icon.png", AscensionPresentation.icon(
                JsonParser.parseString("""
                        {"texture":"demo:textures/icon.png"}
                        """)).orElseThrow());
        for (String bad : List.of("null", "[]", "{}", "\"\"", "true", "{\"item\":42}",
                "{\"texture\":\"Bad Icon\"}", "\"demo:../bad.png\"")) {
            assertTrue(AscensionPresentation.icon(JsonParser.parseString(bad)).isEmpty(), bad);
        }
    }

    @Test
    void packetRoundTripPreservesTranslationsAndLeavesServerOnlyRulesBehind() {
        var reward = reward("""
                {"id":"demo:gift","display_name":{"translate":"demo.title","fallback":"Bright star"},
                 "description":{"text":"First ","extra":[{"text":"light"}],
                   "click_event":{"action":"run_command","command":"/op Dev"}},
                 "offer_weight":8,"unique_group":"hidden",
                 "components":[{"type":"worldawakened:luck_bonus","parameters":{"amount":0.75}}]}
                """);
        var card = AscensionPresentation.choice(reward, Map.of());
        var open = new WorldAwakenedOpenAscensionOfferPayload("wao_test0001",
                Component.literal("Offer"), Component.literal("An offer"), "demo:rain", "demo:sun", List.of(card), 23);
        var received = roundTrip(WorldAwakenedOpenAscensionOfferPayload.STREAM_CODEC, open);
        var choice = received.choices().getFirst();
        assertTrue(choice.nameText().getContents() instanceof TranslatableContents translated
                && translated.getKey().equals("demo.title"));
        assertEquals("Bright star", choice.name());
        assertEquals("First light", choice.description());
        assertTrue(choice.descriptionText().getStyle().getClickEvent() == null);
        assertEquals("+0.75", choice.effects().getFirst().value());
        assertFalse(received.toString().contains("hidden"));
        var notice = new WorldAwakenedAscensionNoticePayload(open.titleText(), open.theme(), open.globalTheme(), true);
        assertEquals(notice, roundTrip(WorldAwakenedAscensionNoticePayload.STREAM_CODEC, notice));
    }

    @Test
    void acknowledgementsCorrelateAttemptsAndDistinguishRetriableRejections() {
        var request = new WorldAwakenedSelectAscensionRewardPayload("wao_test0001", "test:gift", "attempt-1", 19L);
        assertEquals(request, roundTrip(WorldAwakenedSelectAscensionRewardPayload.STREAM_CODEC, request));
        for (String reason : List.of("reward_ineligible", "ascension_disabled", "pending_instance_missing_or_stale",
                "invalid_request", "reward_not_in_offer", "offer_or_reward_missing", "view_expired", "selected")) {
            boolean accepted = reason.equals("selected");
            var result = new ChooseResult(accepted ? ChooseStatus.ACCEPTED : ChooseStatus.REJECTED, reason);
            var reply = WorldAwakenedAscensionResultPayload.reply(request, result);
            assertEquals(reply, roundTrip(WorldAwakenedAscensionResultPayload.STREAM_CODEC, reply));
            assertEquals(request.requestId(), reply.requestId());
            assertEquals(request.offerInstanceId(), reply.offerInstanceId());
            assertEquals(request.rewardId(), reply.rewardId());
            assertEquals(accepted, reply.success());
            assertEquals(accepted, reply.messageKey().isEmpty());
            assertEquals(!accepted && !reason.equals("reward_ineligible"), reply.close());
        }
    }

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T packet) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.OTHER);
        try {
            codec.encode(buffer, packet);
            T decoded = codec.decode(buffer);
            assertEquals(0, buffer.readableBytes());
            return decoded;
        } finally {
            buffer.release();
        }
    }

    private static AscensionRewardDefinition reward(String json) {
        return AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }
}
