package net.sprocketgames.worldawakened.client.render;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MutationNameplateVisibilityTest {
    @Test void defaultDistanceBoundaryAndDisabledRejectBeforeTracing() {
        var policy = new MutationNameplateVisibility();
        var id = UUID.randomUUID();
        var calls = new AtomicInteger();
        assertTrue(policy.visible(id, 1, Vec3.ZERO, new Vec3(0,0,12), new Vec3(0,1,12), true, 12, () -> { calls.incrementAndGet(); return true; }));
        assertFalse(policy.visible(id, 1, Vec3.ZERO, new Vec3(0,0,12.001), new Vec3(0,1,12), true, 12, () -> { throw new AssertionError("out of range traced"); }));
        assertFalse(policy.visible(id, 1, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, false, 12, () -> { throw new AssertionError("disabled traced"); }));
        assertEquals(1, calls.get());
    }

    @Test void cameraAndTargetMovementAndWorldTicksInvalidateVisibility() {
        var policy = new MutationNameplateVisibility();
        var id = UUID.randomUUID();
        var target = new Vec3(0,1,6);
        assertTrue(policy.visible(id, 1, Vec3.ZERO, target, target, true, 12, () -> true));
        assertTrue(policy.visible(id, 1, Vec3.ZERO, target, target, true, 12, () -> { throw new AssertionError("cache missed"); }));
        assertFalse(policy.visible(id, 1, new Vec3(1,0,0), target, target, true, 12, () -> false));
        assertFalse(policy.visible(id, 1, new Vec3(1,0,0), target.add(1,0,0), target.add(1,0,0), true, 12, () -> false));
        assertFalse(policy.visible(id, 2, Vec3.ZERO, target, target, true, 12, () -> false));
        assertEquals(4, policy.raysThisFrame());
    }

    @Test void crowdedFrameIsBoundedAndExhaustionHidesNames() {
        var policy = new MutationNameplateVisibility();
        var calls = new AtomicInteger();
        for (int i=0;i<5000;i++) {
            boolean result = policy.visible(new UUID(0,i), 1, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, true, 12,
                    () -> { calls.incrementAndGet(); return true; });
            assertEquals(i < MutationNameplateVisibility.MAX_RAYS_PER_FRAME, result);
        }
        assertEquals(128,calls.get());
        policy.beginFrame();
        assertTrue(policy.visible(new UUID(1,1),1,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,true,12,()->true));
        policy.clear();
        assertFalse(policy.visible(new UUID(1,1),1,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO,true,12,()->false));
    }
}
