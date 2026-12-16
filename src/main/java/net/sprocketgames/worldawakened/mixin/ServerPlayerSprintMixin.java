package net.sprocketgames.worldawakened.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionRewardEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerSprintMixin {
    // Restrict the discount to sprint distance and sprint jumps. Swimming and combat remain unchanged.
    @ModifyArg(method = "checkMovementStatistics",
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/stats/Stats;SPRINT_ONE_CM:Lnet/minecraft/resources/Identifier;")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V", ordinal = 0),
            index = 0)
    private float worldAwakened$sprintDistance(float cost) {
        return (float)(cost * (1 - WorldAwakenedAscensionRewardEffects.bonus((ServerPlayer)(Object)this, "sprint_efficiency")));
    }

    @ModifyArg(method = "jumpFromGround",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V", ordinal = 0),
            index = 0)
    private float worldAwakened$sprintJump(float cost) {
        return (float)(cost * (1 - WorldAwakenedAscensionRewardEffects.bonus((ServerPlayer)(Object)this, "sprint_efficiency")));
    }
}
