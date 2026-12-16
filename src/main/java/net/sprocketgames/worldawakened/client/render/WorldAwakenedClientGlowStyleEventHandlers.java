package net.sprocketgames.worldawakened.client.render;

import com.google.common.reflect.TypeToken;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

public final class WorldAwakenedClientGlowStyleEventHandlers {
    public void onRegisterRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {},
                WorldAwakenedClientGlowStyleService::applyGlowStyle);
    }

    public void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        WorldAwakenedClientGlowStyleService.removeGlowStyle(event.getEntity().getId());
    }

    public void onClientTickPost(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) {
            WorldAwakenedClientGlowStyleService.clearAll();
        }
    }
}
