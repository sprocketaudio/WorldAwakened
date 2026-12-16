package net.sprocketgames.worldawakened.mutator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

class MobAbilityStateTest {
    private static final Identifier HUSK = Identifier.withDefaultNamespace("husk");
    private static final Identifier STRAY = Identifier.withDefaultNamespace("stray");

    private static MobAbilityState roundTrip(MobAbilityState original) {
        var codec = MobAbilityState.CODEC.codec();
        var nbt = codec.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
        return codec.parse(NbtOps.INSTANCE, nbt).getOrThrow();
    }

    @Test
    void compileNormalizesTagsAndFreezesNumericSettingsBeforeSpawn() {
        var params = new JsonObject();
        params.addProperty("seconds", 1.21);
        var cooldown = MobAbilities.Settings.compile("summon_cooldown", params);
        params.addProperty("seconds", 500);
        assertEquals(25, cooldown.value());

        var summon = new JsonObject();
        summon.addProperty("entity_tag", "#example:guards");
        var tag = MobAbilities.Settings.compile("reinforcement_summon", summon);
        assertEquals(Identifier.parse("example:guards"), tag.tag().location());
        summon.addProperty("entity_tag", "example:guards");
        assertEquals(tag, MobAbilities.Settings.compile("death_spawn", summon));
        summon.remove("entity_tag");
        summon.addProperty("entity", "minecraft:husk");
        assertEquals(HUSK, MobAbilities.Settings.compile("death_spawn", summon).entity());
    }

    @Test
    void cooldownSurvivesSerializationAndAppliesToFailedPlacementWithoutConsumingCap() {
        MobAbilityState state = new MobAbilityState();
        state.reinforcement = HUSK;
        state.cap = 1;
        state.intervalTicks = 30;
        var attempts = new AtomicInteger();

        assertFalse(state.tryReinforcement(100, () -> attempts.incrementAndGet() > 0));
        assertFalse(state.tryReinforcement(129, () -> attempts.incrementAndGet() > 0));
        assertEquals(0, attempts.get());
        assertFalse(state.tryReinforcement(130, () -> attempts.incrementAndGet() == 0));
        assertEquals(0, state.spawned);
        state = roundTrip(state);
        assertEquals(HUSK, state.reinforcement);
        assertEquals(30, state.intervalTicks);
        assertEquals(1, state.cap);
        assertFalse(state.tryReinforcement(159, () -> attempts.incrementAndGet() > 0));
        assertTrue(state.tryReinforcement(160, () -> attempts.incrementAndGet() > 0));
        state = roundTrip(state);
        assertEquals(1, state.spawned);
        assertFalse(state.tryReinforcement(2000, () -> attempts.incrementAndGet() > 0));
        assertEquals(2, attempts.get());
        assertFalse(state.hasActiveAbility());
    }

    @Test
    void oneDeathChildIsIndependentOfReinforcementCountAndPersistedMovement() {
        var state = new MobAbilityState();
        state.deathSpawn = STRAY;
        state.reinforcement = HUSK;
        state.spawned = state.cap;
        state.wallSense = true;
        state.antiKite = true;
        state.burst = 0.8;
        state.nextBurst = 160;
        var loaded = roundTrip(state);
        assertTrue(loaded.hasActiveAbility());
        assertTrue(loaded.wallSense);
        assertTrue(loaded.antiKite);
        assertEquals(0.8, loaded.burst);
        assertEquals(160, loaded.nextBurst);
        assertEquals(STRAY, loaded.consumeDeathSpawn());
        assertNull(loaded.consumeDeathSpawn());
        assertNull(roundTrip(loaded).consumeDeathSpawn());
    }

    @Test
    void invalidStateCannotEnableUnboundedSpawnsOrBurst() {
        var state = new MobAbilityState();
        state.reinforcement = HUSK;
        state.deathSpawn = STRAY;
        var tag = state.save();
        tag.putInt("cap", Integer.MAX_VALUE);
        tag.putDouble("burst", Double.POSITIVE_INFINITY);
        var loaded = MobAbilityState.load(tag);
        assertNull(loaded.reinforcement);
        assertEquals(0, loaded.burst);
        assertEquals(STRAY, loaded.consumeDeathSpawn());

        tag.putInt("cap", 2);
        tag.putInt("spawned", -5);
        assertNull(MobAbilityState.load(tag).reinforcement);
        tag.putInt("spawned", 1);
        tag.putInt("interval_ticks", 0);
        assertNull(MobAbilityState.load(tag).reinforcement);
    }

    @Test
    void antiKiteOnlyPursuesStalledTargetsAtRange() {
        var state = new MobAbilityState();
        assertFalse(state.stalled(2, 10));
        assertFalse(state.stalled(2, 8));
        assertTrue(state.stalled(2, 8));
        assertTrue(state.stalled(2, 9));
        assertFalse(state.stalled(3, 10));
        assertFalse(state.stalled(3, 4));
        assertFalse(state.stalled(3, 5));
        state.resetPursuit();
        assertFalse(state.stalled(3, 8));
    }

    @Test
    void burstsRespectDistanceHeightAndImpulseLimits() {
        Vec3 impulse = MobAbilities.burstImpulse(new Vec3(-3, 1, 4), 1.25);
        assertEquals(-0.75, impulse.x, 1.0E-8);
        assertEquals(0, impulse.y);
        assertEquals(1, impulse.z, 1.0E-8);
        assertEquals(Vec3.ZERO, MobAbilities.burstImpulse(new Vec3(0, 0, 2), 1));
        assertEquals(Vec3.ZERO, MobAbilities.burstImpulse(new Vec3(6, 3, 0), 1));
        assertEquals(Vec3.ZERO, MobAbilities.burstImpulse(new Vec3(13, 0, 0), 1));
        assertEquals(Vec3.ZERO, MobAbilities.burstImpulse(new Vec3(5, 0, 0), 3));
        assertEquals(Vec3.ZERO, MobAbilities.burstImpulse(new Vec3(5, 0, 0), Double.NaN));
    }
}
