package net.sprocketgames.worldawakened.mutator;

import java.util.function.BooleanSupplier;

import com.mojang.serialization.MapCodec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;

/**
 * One persisted server attachment per affected mob. The selected summon types,
 * counters and deadlines belong to this mob, independent of future pack edits.
 */
final class MobAbilityState {
    static final MapCodec<MobAbilityState> CODEC =
            CompoundTag.CODEC.xmap(MobAbilityState::load, MobAbilityState::save).fieldOf("abilities");

    boolean wallSense;
    boolean antiKite;
    double burst;
    Identifier reinforcement;
    Identifier deathSpawn;
    int intervalTicks = 240;
    int cap = 3;
    int spawned;
    long nextSummon;
    long nextBurst;

    // Per-target sample, deliberately forgotten when the mob unloads.
    private int previousTarget = -1;
    private double previousDistance;

    boolean hasActiveAbility() {
        return wallSense || antiKite || burst > 0 || (reinforcement != null && spawned < cap);
    }

    boolean stalled(int targetId, double distance) {
        boolean stalled = targetId == previousTarget && distance >= 6 && distance > previousDistance - 1;
        previousTarget = targetId;
        previousDistance = distance;
        return stalled;
    }

    void resetPursuit() {
        previousTarget = -1;
    }

    boolean tryReinforcement(long now, BooleanSupplier summon) {
        if (reinforcement == null || spawned >= cap) return false;
        if (nextSummon == 0) {
            nextSummon = now + intervalTicks;
            return false;
        }
        if (now < nextSummon) return false;
        // A failed placement or veto also costs a cooldown, never a unit of the lifetime cap.
        nextSummon = now + intervalTicks;
        if (!summon.getAsBoolean()) return false;
        spawned++;
        return true;
    }

    Identifier consumeDeathSpawn() {
        Identifier type = deathSpawn;
        deathSpawn = null;
        return type;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (wallSense) tag.putBoolean("wall_sense", true);
        if (antiKite) tag.putBoolean("anti_kite", true);
        if (burst > 0) {
            tag.putDouble("burst", burst);
            tag.putLong("next_burst", nextBurst);
        }
        if (reinforcement != null) {
            tag.putString("reinforcement", reinforcement.toString());
            tag.putInt("interval_ticks", intervalTicks);
            tag.putInt("cap", cap);
            tag.putInt("spawned", spawned);
            tag.putLong("next_summon", nextSummon);
        }
        if (deathSpawn != null) tag.putString("death_spawn", deathSpawn.toString());
        return tag;
    }

    static MobAbilityState load(CompoundTag tag) {
        var state = new MobAbilityState();
        state.wallSense = tag.getBooleanOr("wall_sense", false);
        state.antiKite = tag.getBooleanOr("anti_kite", false);
        double amount = tag.getDoubleOr("burst", 0.0);
        if (amount > 0 && amount <= 2) {
            state.burst = amount;
            state.nextBurst = Math.max(0L, tag.getLongOr("next_burst", 0L));
        }
        int interval = tag.getIntOr("interval_ticks", 0);
        int cap = tag.getIntOr("cap", 0);
        int spawned = tag.getIntOr("spawned", -1);
        if (interval >= 20 && interval <= 72000 && cap >= 1 && cap <= 16 && spawned >= 0 && spawned <= cap) {
            state.reinforcement = readType(tag, "reinforcement");
            state.intervalTicks = interval;
            state.cap = cap;
            state.spawned = spawned;
            state.nextSummon = Math.max(0L, tag.getLongOr("next_summon", 0L));
        }
        state.deathSpawn = readType(tag, "death_spawn");
        return state;
    }

    private static Identifier readType(CompoundTag tag, String key) {
        String value = tag.getStringOr(key, "");
        return value.isBlank() ? null : Identifier.tryParse(value);
    }
}
