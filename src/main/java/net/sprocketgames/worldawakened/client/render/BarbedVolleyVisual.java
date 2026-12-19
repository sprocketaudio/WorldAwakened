package net.sprocketgames.worldawakened.client.render;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import net.sprocketgames.worldawakened.network.BarbedVolleyPayload;

/** Client-only vanilla pointed-dripstone block displays. No dropped items, pickup, physics or damage. */
public final class BarbedVolleyVisual {
    private static final AtomicInteger IDS = new AtomicInteger(-3_000_000);
    private static final Map<ClientLevel, Map<Integer, Spike[]>> VISUALS = new WeakHashMap<>();
    private BarbedVolleyVisual() {}

    public static void tick() {
        ClientLevel current = Minecraft.getInstance().level;
        var levels = VISUALS.entrySet().iterator();
        while (levels.hasNext()) {
            var level = levels.next();
            if (level.getKey() != current) {
                for (Spike[] spikes : level.getValue().values()) for (Spike spike : spikes)
                    if (spike != null) spike.discard();
                levels.remove();
            } else {
                level.getValue().entrySet().removeIf(entry -> Arrays.stream(entry.getValue())
                        .allMatch(spike -> spike == null || spike.isRemoved()));
            }
        }
    }

    public static void clear() {
        for (var entries : VISUALS.values()) for (Spike[] spikes : entries.values())
            for (Spike spike : spikes) if (spike != null) spike.discard();
        VISUALS.clear();
    }

    public static void show(BarbedVolleyPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Map<Integer, Spike[]> entries = VISUALS.computeIfAbsent(level, ignored -> new HashMap<>());
        Spike[] spikes = entries.computeIfAbsent(payload.entity(), ignored -> new Spike[3]);
        for (int i = 0; i < 3; i++) {
            if (i >= payload.points().size()) {
                if (spikes[i] != null) spikes[i].discard();
                spikes[i] = null;
                continue;
            }
            if (spikes[i] == null || spikes[i].isRemoved()) {
                spikes[i] = new Spike(level);
                spikes[i].setId(IDS.decrementAndGet());
                level.addEntity(spikes[i]);
            }
            Spike spike = spikes[i];
            Vec3 point = payload.points().get(i), direction = payload.directions().get(i);
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            // The model's tip lies on local +Y. Rotate that axis onto the firing vector.
            float pitch = (float) Math.toDegrees(Math.acos(Math.clamp(direction.y, -1, 1)));
            spike.snapTo(point.x, point.y, point.z, yaw, pitch);
            spike.remaining = 3;
        }
        // Remove expired owners as well as their displays; entity IDs may be reused later.
        entries.entrySet().removeIf(entry -> Arrays.stream(entry.getValue()).allMatch(spike -> spike == null || spike.isRemoved()));
    }

    private static final class Spike extends Display.BlockDisplay {
        int remaining = 3;
        Spike(ClientLevel level) {
            super(EntityType.BLOCK_DISPLAY, level);
            CompoundTag tag = new CompoundTag(), block = new CompoundTag(), properties = new CompoundTag();
            block.putString("Name", "minecraft:pointed_dripstone");
            properties.putString("vertical_direction", "up");
            properties.putString("thickness", "tip");
            properties.putString("waterlogged", "false");
            block.put("Properties", properties);
            tag.put("block_state", block);
            CompoundTag transform = new CompoundTag();
            ListTag scale = new ListTag(), translation = new ListTag();
            for (int i = 0; i < 3; i++) {
                scale.add(FloatTag.valueOf(.85F));
                translation.add(FloatTag.valueOf(-.425F));
            }
            transform.put("scale", scale);
            transform.put("translation", translation);
            ListTag rotation = new ListTag();
            for (float value : new float[] {0,0,0,1}) rotation.add(FloatTag.valueOf(value));
            transform.put("left_rotation", rotation);
            transform.put("right_rotation", rotation.copy());
            tag.put("transformation", transform);
            tag.putFloat("view_range", 2);
            CompoundTag light = new CompoundTag();
            light.putInt("block", 15); light.putInt("sky", 15);
            tag.put("brightness", light);
            readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        }
        @Override public void tick() {
            super.tick();
            if (--remaining <= 0) discard();
        }
    }
}
