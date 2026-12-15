package net.sprocketgames.worldawakened.rarity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;

import net.sprocketgames.worldawakened.mutator.component.WorldAwakenedMutationComponentRegistry;
import org.junit.jupiter.api.Test;

class WorldAwakenedRarityAppearanceTest {
    @Test
    void parsesOptionalAppearanceAndRejectsInvalidColour() {
        JsonObject appearance = new JsonObject();
        appearance.addProperty("name_color", "#aa00aa");
        appearance.addProperty("label", "Epic");
        JsonObject glow = new JsonObject(); glow.addProperty("color", "#aa00aa"); glow.addProperty("brightness", 0.6D);
        appearance.add("glow_style", glow);

        WorldAwakenedRarityAppearance resolved = WorldAwakenedRarityAppearance.from(appearance);
        assertEquals(0xAA00AA, resolved.nameColorRgb().orElseThrow());
        assertEquals("Epic", resolved.label().orElseThrow());
        assertTrue(resolved.glowStyle().isPresent());

        appearance.addProperty("name_color", "purple");
        assertTrue(WorldAwakenedRarityAppearance.validate(appearance).isPresent());
    }

    @Test
    void visualComponentsCannotBecomeGeneratedEffectCandidates() {
        assertTrue(WorldAwakenedMutationComponentRegistry.hasLiveRuntimeHandler(
                net.minecraft.resources.ResourceLocation.parse("worldawakened:glow_style")));
        assertFalse(WorldAwakenedMutationComponentRegistry.hasGeneratedRuntimeHandler(
                net.minecraft.resources.ResourceLocation.parse("worldawakened:glow_style")));
    }
}
