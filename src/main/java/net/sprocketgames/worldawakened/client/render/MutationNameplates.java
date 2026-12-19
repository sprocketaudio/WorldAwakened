package net.sprocketgames.worldawakened.client.render;

import com.google.common.reflect.TypeToken;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.network.MutationNameplatePayload;

public final class MutationNameplates {
    private static final ContextKey<Boolean> OWNED = new ContextKey<>(WorldAwakenedConstants.id("mutation_nameplate"));
    private static final Map<Integer, UUID> MUTATED = new HashMap<>();
    private static final MutationNameplateVisibility VISIBILITY = new MutationNameplateVisibility();
    private static ClientLevel currentLevel;

    private MutationNameplates() {}

    private static void checkLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != currentLevel) { MUTATED.clear(); VISIBILITY.clear(); currentLevel = level; }
    }

    public static void receive(MutationNameplatePayload payload) {
        checkLevel();
        if (currentLevel == null) return;
        if (payload.mutated()) {
            UUID previous = MUTATED.put(payload.entityId(), payload.uuid());
            if (previous != null && !previous.equals(payload.uuid())) VISIBILITY.remove(previous);
        }
        else { MUTATED.remove(payload.entityId(), payload.uuid()); VISIBILITY.remove(payload.uuid()); }
    }

    public static void register(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, MutationNameplates::apply);
    }
    public static void frame(RenderFrameEvent.Pre event) { VISIBILITY.beginFrame(); }
    public static void tick(ClientTickEvent.Post event) { checkLevel(); }
    public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel() == currentLevel && owns(event.getEntity())) {
            MUTATED.remove(event.getEntity().getId());
            VISIBILITY.remove(event.getEntity().getUUID());
        }
    }

    public static boolean owns(Entity entity) { return entity.getUUID().equals(MUTATED.get(entity.getId())); }

    public static void apply(Entity entity, EntityRenderState state) {
        boolean owned = owns(entity);
        state.setRenderData(OWNED, owned);
        if (!owned) return;
        Minecraft client = Minecraft.getInstance();
        state.nameTag = null;
        state.scoreText = null;
        if (!entity.hasCustomName() || client.level == null || client.player == null || !Minecraft.renderNames()
                || client.getCameraEntity() == null || entity == client.getCameraEntity()
                || entity.isInvisibleTo(client.player) || entity.isVehicle()) return;
        var team = entity.getTeam();
        if (team != null) {
            var playerTeam = client.player.getTeam();
            boolean allied = playerTeam != null && team.isAlliedTo(playerTeam);
            boolean allowed = switch (team.getNameTagVisibility()) {
                case NEVER -> false;
                case HIDE_FOR_OTHER_TEAMS -> playerTeam == null || allied;
                case HIDE_FOR_OWN_TEAM -> playerTeam == null || !allied;
                default -> true;
            };
            if (!allowed) return;
        }
        Vec3 camera = client.gameRenderer.getMainCamera().position();
        Vec3 position = entity.getPosition(state.partialTick);
        Vec3 target = entity.getEyePosition(state.partialTick);
        if (!VISIBILITY.visible(entity.getUUID(), client.level.getGameTime(), camera, position, target,
                WorldAwakenedClientConfig.MUTATION_NAMEPLATES.get(), WorldAwakenedClientConfig.MUTATION_NAMEPLATE_DISTANCE.get(),
                () -> client.level.clip(new ClipContext(camera, target, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, client.getCameraEntity())).getType() == HitResult.Type.MISS)) return;
        state.nameTag = entity.getDisplayName();
        state.nameTagAttachment = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(state.partialTick));
    }

    /** Cancel both vanilla passes and submit only the depth-tested nameplate path. */
    public static void render(RenderNameTagEvent.DoRender event) {
        EntityRenderState state = event.getEntityRenderState();
        if (!Boolean.TRUE.equals(state.getRenderData(OWNED))) return;
        renderDepthTested(event);
    }

    static void renderDepthTested(RenderNameTagEvent.DoRender event) {
        EntityRenderState state = event.getEntityRenderState();
        event.setCanceled(true);
        if (state.nameTag != null) event.getSubmitNodeCollector().submitNameTag(event.getPoseStack(), state.nameTagAttachment,
                0, event.getContent(), false, state.lightCoords, state.distanceToCameraSq, event.getCameraRenderState());
    }

    public static int raysThisFrame() { return VISIBILITY.raysThisFrame(); }
}
