package net.sprocketgames.worldawakened.progression.trigger;

import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class WorldAwakenedTriggerEventHandlers {
    private final WorldAwakenedTriggerService triggerService;

    public WorldAwakenedTriggerEventHandlers(WorldAwakenedTriggerService triggerService) {
        this.triggerService = triggerService;
    }

    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Identifier toDimension = event.getTo().identifier();
        triggerService.onPlayerEnteredDimension(player, toDimension);
    }

    public void onAdvancementCompleted(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getProgressType() != AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT) return;
        // Earn events require a display. Criterion grants also cover hidden machine and ritual milestones.
        if (completedNow(event.getAdvancement().value().requirements(), event.getAdvancementProgress(), event.getCriterionName())) {
            triggerService.onAdvancementCompleted(player, event.getAdvancement().id());
        }
    }

    static boolean completedNow(net.minecraft.advancements.AdvancementRequirements requirements,
            net.minecraft.advancements.AdvancementProgress progress, String granted) {
        if (!progress.isDone()) return false;
        // A second alternative in an already satisfied OR group is not a new completion.
        return !requirements.test(name -> {
            var criterion = progress.getCriterion(name);
            return !name.equals(granted) && criterion != null && criterion.isDone();
        });
    }

    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            triggerService.reconcileInspectableTriggers(player);
        }
    }

    public void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        ServerPlayer killer = attacker instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        triggerService.onEntityKilled(level, killer, event.getEntity());
    }

    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!event.getCrafting().isEmpty()) {
            triggerService.onItemCrafted(player, BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()));
        }
    }

    public void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!event.isCanceled()) triggerService.onBlockPlaced(player, BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()));
    }

    public void onBlockBroken(BreakBlockEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        if (!event.isCanceled()) triggerService.onBlockBroken(player, BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()));
    }

    public void onLevelTickPost(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension())
                || level.getGameTime() % 20L != 0L) {
            return;
        }
        triggerService.onWorldDayMilestone(level);
    }
}
