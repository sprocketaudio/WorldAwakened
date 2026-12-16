package net.sprocketgames.worldawakened.ascension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

class AscensionPreviewTest {
    @Test
    void samplesUseAvailableRaritiesAndWorkInAnEmptyProfile() {
        for (int count = 1; count <= 5; count++) {
            var offer = AscensionPreview.samples(count, new JsonArray(), "", "pack:global");
            assertEquals(count, offer.choices().size());
            assertEquals(0L, offer.revision());
            assertEquals("preview", offer.instanceId());
            assertTrue(offer.choices().stream().allMatch(choice -> !choice.icon().isEmpty()
                    && choice.rarityId().isEmpty() && !choice.effects().isEmpty()));
        }
        var rarities = array("""
                [{"id":"test:bright","display_name":"Bright","minimum_power":80,"appearance":{"name_color":"#EDF807"}},
                 {"id":"test:muted","display_name":"Muted","minimum_power":0},
                 {"id":"test:off","display_name":"Disabled","enabled":false,"minimum_power":90}]
                """);
        var offer = AscensionPreview.samples(2, rarities, "pack:custom", "pack:global");
        assertEquals("test:muted", offer.choices().getFirst().rarityId());
        assertEquals("test:bright", offer.choices().getLast().rarityId());
        assertEquals(0xEDF807, offer.choices().getLast().rarityColor());
    }

    @Test
    void generatedPreviewUsesAnIsolatedRepeatableSeedAndTheAuthoredValues() {
        var offer = JsonParser.parseString("""
                {"id":"test:generated","display_name":"Momentum","description":"Keep moving.",
                 "effect_generation_pool":"test:pool","choice_count":2}
                """).getAsJsonObject();
        var effects = array("""
                [{"id":"test:speed","scope":"ascension","effect_type":"worldawakened:movement_speed_bonus",
                  "parameters":{"amount":0.015},"power":18,"name_descriptor":"Swiftness"}]
                """);
        var pools = array("""
                [{"id":"test:pool","scope":"ascension","configured_effects":["test:speed"]}]
                """);
        var original = offer.deepCopy();
        var result = AscensionPreview.configured(offer, new JsonArray(), effects, pools, new JsonArray(),
                3, "pack:custom", "pack:global").orElseThrow();
        assertEquals(2, result.choices().size());
        assertEquals("Momentum", result.title());
        assertEquals("Keep moving.", result.description());
        assertEquals("pack:custom", result.theme());
        assertEquals("Swiftness", result.choices().getFirst().name());
        assertEquals("+0.015", result.choices().getFirst().effects().getFirst().value());
        assertEquals(result, AscensionPreview.configured(offer, new JsonArray(), effects, pools, new JsonArray(),
                3, "pack:custom", "pack:global").orElseThrow());
        assertEquals(original, offer);
    }

    @Test
    void taggedRewardsAndMultipleBenefitsUseTheNormalPresentationFormatter() {
        var offer = JsonParser.parseString("""
                {"id":"test:offer","display_name":"Choice","candidate_reward_tags":["test:pool"],"choice_count":1}
                """).getAsJsonObject();
        var rewards = array("""
                [{"id":"test:reward","display_name":"Aegis","tags":["test:pool"],
                  "components":[{"type":"worldawakened:armor_bonus","parameters":{"amount":1}},
                                {"type":"worldawakened:max_health_bonus","parameters":{"amount":2}}]}]
                """);
        var result = AscensionPreview.configured(offer, rewards, new JsonArray(), new JsonArray(),
                new JsonArray(), 3, "", "pack:global").orElseThrow();
        assertEquals("Aegis", result.choices().getFirst().name());
        assertEquals(2, result.choices().getFirst().effects().size());
        assertTrue(AscensionPreview.configured(offer, new JsonArray(), new JsonArray(), new JsonArray(),
                new JsonArray(), 3, "", "pack:global").isEmpty());
    }

    private static JsonArray array(String json) {
        return JsonParser.parseString(json).getAsJsonArray();
    }
}
