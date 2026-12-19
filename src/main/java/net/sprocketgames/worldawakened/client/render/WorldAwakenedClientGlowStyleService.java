package net.sprocketgames.worldawakened.client.render;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedGlowStyleState;

public final class WorldAwakenedClientGlowStyleService {
    private static final Map<Integer, net.sprocketgames.worldawakened.network.WorldAwakenedGlowStylePayload> ACTIVE_GLOW_STYLES = new HashMap<>();

    private WorldAwakenedClientGlowStyleService() {
    }

    public static void upsertGlowStyle(int entityId, WorldAwakenedGlowStyleState.GlowStyleDefinition style) {
        upsertGlowStyles(new net.sprocketgames.worldawakened.network.WorldAwakenedGlowStylePayload(entityId,java.util.List.of(new WorldAwakenedGlowStyleState.OwnedStyle("appearance",style)),20,5));
    }

    public static void upsertGlowStyles(net.sprocketgames.worldawakened.network.WorldAwakenedGlowStylePayload payload) {
        ACTIVE_GLOW_STYLES.put(payload.entityId(),payload);
    }

    public static void removeGlowStyle(int entityId) {
        ACTIVE_GLOW_STYLES.remove(entityId);
    }

    public static void clearAll() {
        ACTIVE_GLOW_STYLES.clear();
    }

    // Use the normal outline pass so culling, interpolation and render ordering stay with Minecraft.
    static void applyGlowStyle(Entity entity, EntityRenderState state) {
        int sensed = DetectionOverlay.outline(entity);
        int mutation = mutationOutline(entity, state.partialTick);
        if (mutation != 0) state.outlineColor = mutation;
        else if (sensed != 0) state.outlineColor = sensed;
    }

    static int preferredOutline(int mutation, int sensed) {
        return mutation != 0 ? mutation : sensed;
    }

    private static int mutationOutline(Entity entity, float partialTick) {
        if (ACTIVE_GLOW_STYLES.isEmpty()) {
            return 0;
        }
        var payload = ACTIVE_GLOW_STYLES.get(entity.getId());
        if (payload == null) {
            return 0;
        }
        if (!entity.isAlive()) {
            removeGlowStyle(entity.getId());
            return 0;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (entity.level() != minecraft.level) {
            return 0;
        }
        boolean occluded = payload.styles().stream().anyMatch(entry -> !entry.style().seeThroughWalls())
                && isFullyOccluded(minecraft,minecraft.getCameraEntity(),minecraft.gameRenderer.getMainCamera().position(),entity);
        double ticks=entity.level().getGameTime()+partialTick;
        var frame=net.sprocketgames.worldawakened.mutator.GlowColorCycle.sample(payload.styles(),occluded,ticks,
                payload.holdTicks(),payload.transitionTicks());
        if(frame.isEmpty())return 0;
        int a=resolvePulsedColor(ticks,frame.get().from()), b=resolvePulsedColor(ticks,frame.get().to());
        float t=frame.get().blend();
        int r=Math.round((a>>16&255)*(1-t)+(b>>16&255)*t);
        int g=Math.round((a>>8&255)*(1-t)+(b>>8&255)*t);
        int blue=Math.round((a&255)*(1-t)+(b&255)*t);
        return ARGB.opaque(r<<16|g<<8|blue);
    }
    private static boolean isFullyOccluded(
            Minecraft minecraft,
            Entity cameraEntity,
            Vec3 cameraPosition,
            Entity target) {
        if (minecraft.level == null || cameraEntity == null) {
            return false;
        }
        Vec3 center = target.getBoundingBox().getCenter();
        double verticalOffset = target.getBbHeight() * 0.45D;
        Vec3 top = center.add(0.0D, verticalOffset, 0.0D);
        Vec3 bottom = center.add(0.0D, -verticalOffset, 0.0D);

        return !hasClearLineOfSight(minecraft, cameraEntity, cameraPosition, center)
                && !hasClearLineOfSight(minecraft, cameraEntity, cameraPosition, top)
                && !hasClearLineOfSight(minecraft, cameraEntity, cameraPosition, bottom);
    }

    private static boolean hasClearLineOfSight(
            Minecraft minecraft,
            Entity cameraEntity,
            Vec3 start,
            Vec3 end) {
        ClipContext context = new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cameraEntity);
        HitResult hitResult = minecraft.level.clip(context);
        return hitResult.getType() == HitResult.Type.MISS;
    }

    private static int resolvePulsedColor(double ticks,
            WorldAwakenedGlowStyleState.GlowStyleDefinition style) {
        int baseColor = style.colorRgb() & 0x00FFFFFF;
        float brightnessScale = Mth.clamp(
                style.brightness(),
                WorldAwakenedGlowStyleState.MIN_BRIGHTNESS,
                WorldAwakenedGlowStyleState.MAX_BRIGHTNESS);
        if (style.pulse()) {
            float phase = (float)ticks * (0.15F * style.pulseSpeed());
            float pulseSwing = Mth.clamp(style.pulseStrength() * 1.8F, 0.12F, 0.55F);
            brightnessScale *= 1.0F + (Mth.sin(phase) * pulseSwing);
            brightnessScale = Mth.clamp(
                    brightnessScale,
                    WorldAwakenedGlowStyleState.MIN_BRIGHTNESS,
                    WorldAwakenedGlowStyleState.MAX_BRIGHTNESS);
        }

        int red = Mth.clamp(Math.round(((baseColor >> 16) & 0xFF) * brightnessScale), 0, 255);
        int green = Mth.clamp(Math.round(((baseColor >> 8) & 0xFF) * brightnessScale), 0, 255);
        int blue = Mth.clamp(Math.round((baseColor & 0xFF) * brightnessScale), 0, 255);
        return (red << 16) | (green << 8) | blue;
    }
}
