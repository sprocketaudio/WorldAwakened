package net.sprocketgames.worldawakened.mutator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.sprocketgames.worldawakened.mutator.component.WorldAwakenedMutationComponentRegistry;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BarbedVolleyTest {
    @Test void rejectsRetiredGuardAndParameters() {
        assertTrue(WorldAwakenedMutationComponentRegistry.lookup(Identifier.parse("worldawakened:barbed_guard")).isEmpty());
        assertFalse(ReactiveMoves.handles("barbed_guard"));
        assertTrue(BarbedVolley.validate(JsonParser.parseString("{\"duration_ticks\":40}").getAsJsonObject()).isPresent());
        assertTrue(WorldAwakenedMutationComponentRegistry.lookup(Identifier.parse("worldawakened:barbed_volley")).isPresent());
    }

    @Test void boundsWarningAndProjectileWork() {
        for (String raw : new String[] {"{\"warning_ticks\":19}", "{\"warning_ticks\":20.5}",
                "{\"projectile_speed\":0}", "{\"projectile_speed\":2.1}", "{\"range\":49}",
                "{\"spread_degrees\":61}", "{\"shared_pause_ticks\":-1}"})
            assertTrue(BarbedVolley.validate(JsonParser.parseString(raw).getAsJsonObject()).isPresent(), raw);
        JsonObject nan = new JsonObject(); nan.addProperty("damage", Double.NaN);
        assertTrue(BarbedVolley.validate(nan).isPresent());
        assertTrue(BarbedVolley.validate(JsonParser.parseString("""
                {"range":16,"warning_ticks":40,"spread_degrees":15,"projectile_speed":0.45,
                 "damage":6,"cooldown_ticks":100,"shared_pause_ticks":0}
                """).getAsJsonObject()).isEmpty());
    }

    @Test void fanPreservesLockedCentreAndAuthoredHalfAngle() {
        Vec3 centre = new Vec3(7, 3, -2).normalize();
        Vec3[] directions = BarbedVolley.directions(Vec3.ZERO, centre.scale(12), 15);
        assertEquals(0, directions[1].distanceTo(centre), .00001);
        for (Vec3 direction : directions) assertEquals(1, direction.length(), .00001);
        assertEquals(directions[0].y, directions[2].y, .00001);
        Vec3[] flat = BarbedVolley.directions(Vec3.ZERO, new Vec3(0,0,10), 15);
        assertEquals(Math.cos(Math.toRadians(15)), flat[0].dot(flat[1]), .00001);
        assertEquals(-flat[0].x, flat[2].x, .00001);
    }
}
