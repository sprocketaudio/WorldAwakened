package net.sprocketgames.worldawakened.client.render;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.world.phys.Vec3;

/** A frame budget fails closed; exact-position cache hits never spend another ray. */
public final class MutationNameplateVisibility {
    public static final int MAX_RAYS_PER_FRAME = 128;
    private record Sample(long tick, Vec3 camera, Vec3 target, boolean clear) {}
    private final Map<UUID, Sample> samples = new HashMap<>();
    private int rays;

    public void beginFrame() { rays = 0; }
    public int raysThisFrame() { return rays; }
    public void remove(UUID id) { samples.remove(id); }
    public void clear() { samples.clear(); rays = 0; }

    public boolean visible(UUID id, long tick, Vec3 camera, Vec3 position, Vec3 sightTarget,
            boolean enabled, double distance, BooleanSupplier lineOfSight) {
        if (!enabled || camera.distanceToSqr(position) > distance * distance) return false;
        Sample previous = samples.get(id);
        if (previous != null && previous.tick == tick && previous.camera.equals(camera) && previous.target.equals(sightTarget))
            return previous.clear;
        if (rays >= MAX_RAYS_PER_FRAME) return false;
        rays++;
        boolean clear = lineOfSight.getAsBoolean();
        samples.put(id, new Sample(tick, camera, sightTarget, clear));
        return clear;
    }
}
