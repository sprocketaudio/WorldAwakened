package net.sprocketgames.worldawakened.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.sprocketgames.worldawakened.client.render.DetectionOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class PlayerDetectionMixin {
    // Culling integrations decide visibility before NeoForge extracts the coloured render state.
    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void worldAwakened$showDetected(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && DetectionOverlay.outline(entity) != 0) result.setReturnValue(true);
    }
}
