package net.sprocketgames.worldawakened.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionRewardEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LivingEntity.class)
abstract class LivingEntityRevivalMixin {
    // This call only runs once the death-protection item has actually been consumed.
    @ModifyArg(method = "checkTotemDeathProtection",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"),
            index = 0)
    private float worldAwakened$revivalHealth(float health) {
        if ((Object)this instanceof ServerPlayer player) {
            return (float)(health + WorldAwakenedAscensionRewardEffects.bonus(player, "extra_revival_buffer"));
        }
        return health;
    }
}
