package net.sprocketgames.worldawakened.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MutationNameplateRenderTest {
    @Test void managedNameNeverSubmitsSeeThroughPass() {
        EntityRenderState state = new EntityRenderState();
        state.nameTag = Component.literal("Mutation");
        state.nameTagAttachment = new Vec3(0,2,0);
        var collector = mock(SubmitNodeCollector.class);
        var poses = new PoseStack();
        var camera = new CameraRenderState();
        var event = new RenderNameTagEvent.DoRender(state,state.nameTag,null,poses,collector,camera,0);
        MutationNameplates.renderDepthTested(event);
        assertTrue(event.isCanceled());
        verify(collector).submitNameTag(poses,state.nameTagAttachment,0,state.nameTag,false,state.lightCoords,state.distanceToCameraSq,camera);
        assertFalse(state.isDiscrete,"nameplate policy changed other render state");
    }

    @Test void ordinaryNamesAreUntouched() {
        var state = new EntityRenderState();
        state.nameTag = Component.literal("Ordinary");
        var collector = mock(SubmitNodeCollector.class);
        var event = new RenderNameTagEvent.DoRender(state,state.nameTag,null,new PoseStack(),collector,new CameraRenderState(),0);
        MutationNameplates.render(event);
        assertFalse(event.isCanceled());
        verifyNoInteractions(collector);
        assertEquals("Ordinary",state.nameTag.getString());
    }
}
