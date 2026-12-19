package net.sprocketgames.worldawakened.invasion;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.common.Tags;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance;
import static net.sprocketgames.worldawakened.invasion.EncounterPlan.*;

final class EncounterSpawner {
    static final String OWNER = "worldawakened:encounter";
    record Attempt(Mob mob, String reason) {}
    static Attempt fail(String reason) { return new Attempt(null, reason); }

    static Entry choose(Wave wave, ServerLevel level, boolean commander) {
        if (commander) return wave.commander();
        if (wave.elite() != null && level.getRandom().nextDouble() < wave.eliteChance()) return wave.elite();
        int left = level.getRandom().nextInt(wave.pool().stream().mapToInt(Entry::weight).sum());
        for (var entry : wave.pool()) if ((left -= entry.weight()) < 0) return entry;
        throw new IllegalStateException("Empty encounter pool");
    }

    private static EntityType<?> type(ServerLevel level, BlockPos pos, String key) {
        if (key.equals("biome")) return level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER)
                .getRandom(level.getRandom()).map(data -> data.type()).orElse(null);
        if (key.startsWith("#")) {
            var tag = TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(key.substring(1)));
            return BuiltInRegistries.ENTITY_TYPE.get(tag).flatMap(set -> set.getRandomElement(level.getRandom()))
                    .map(holder -> holder.value()).orElse(null);
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(key)).orElse(null);
    }

    private static boolean safe(ServerLevel level, Mob mob) {
        var box = mob.getBoundingBox();
        var low = BlockPos.containing(box.minX, box.minY, box.minZ);
        var high = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        return level.getWorldBorder().isWithinBounds(box) && !level.isOutsideBuildHeight(low)
                && !level.isOutsideBuildHeight(high) && level.hasChunksAt(low,high)
                && level.noCollision(mob,box) && !level.containsAnyLiquid(box);
    }

    static Attempt place(ServerPlayer target, Settings s, Wave wave, Entry entry, String instance) {
        var level = target.level();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return fail("Peaceful difficulty");
        var random = level.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        double distance = s.minDistance() + random.nextDouble() * (s.maxDistance() - s.minDistance());
        var center = target.blockPosition();
        var column = center.offset((int)Math.round(Math.cos(angle)*distance),0,(int)Math.round(Math.sin(angle)*distance));
        if (!level.hasChunksAt(column.offset(-3,0,-3),column.offset(3,0,3))) return fail("Unloaded chunks");
        BlockPos pos = null;
        for (int i=0; i<=s.vertical()*2; i++) {
            var p = column.above(i % 2 == 0 ? i/2 : -(i+1)/2);
            if (level.isOutsideBuildHeight(p) || !level.getWorldBorder().isWithinBounds(p)) continue;
            var floor = level.getBlockState(p.below());
            if (!level.isEmptyBlock(p) || !level.isEmptyBlock(p.above()) || !floor.isSolidRender()
                    || floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE)
                    || !floor.getFluidState().isEmpty()) continue;
            pos = p;
            break;
        }
        if (pos == null) return fail("No safe supporting surface");
        if (level.getBrightness(LightLayer.BLOCK,pos) > s.light() || s.sky() && !level.canSeeSky(pos))
            return fail("Light or sky restriction");
        for (var player : level.players()) {
            if (!player.isSpectator() && player.distanceToSqr(pos.getX()+.5,pos.getY(),pos.getZ()+.5)
                    < s.minDistance()*s.minDistance()) return fail("Too close to a player");
        }
        var type = type(level,pos,entry.entity());
        if (type == null || type.getCategory() != MobCategory.MONSTER || !type.isEnabled(level.enabledFeatures())
                || type.builtInRegistryHolder().is(Tags.EntityTypes.BOSSES)) return fail("Missing or disallowed enemy " + entry.entity());
        if (!(type.create(level,EntitySpawnReason.EVENT) instanceof Mob mob)) return fail("Cannot create enemy");
        mob.snapTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,random.nextFloat()*360,0);
        if (!safe(level,mob) || !mob.checkSpawnObstruction(level)) return fail("Obstructed position");
        if (s.hidden() && target.hasLineOfSight(mob)) return fail("Visible to target");
        if (!EventHooks.checkSpawnPosition(mob,level,EntitySpawnReason.EVENT)) return fail("Spawn rules denied");
        mob.getPersistentData().putString(OWNER,instance);
        EventHooks.finalizeMobSpawn(mob,level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.EVENT,null);
        if (mob.isSpawnCancelled() || mob.isRemoved() || !safe(level,mob) || mob.isPassenger() || mob.isVehicle())
            return fail("Final spawn denied");
        if (!entry.mutations().isEmpty() || random.nextDouble() < wave.mutation()) {
            boolean applied = WorldAwakenedMod.MUTATOR_SERVICE.applyEncounter(level,mob,wave.mutationPool(),
                    entry.mutations(),random.nextDouble() < wave.extra(),target);
            if (!applied && (!entry.mutations().isEmpty() || wave.mutation() == 1)) return fail("No eligible mutation combination");
        }
        WorldAwakenedMutationProvenance.markPipelineProcessed(mob.getPersistentData());
        scale(mob.getAttribute(Attributes.MAX_HEALTH),wave.health());
        scale(mob.getAttribute(Attributes.ATTACK_DAMAGE),wave.damage());
        mob.setHealth(mob.getMaxHealth());
        if (!entry.name().isBlank()) mob.setCustomName(Component.literal(entry.name()));
        if (mob.canAttack(target)) mob.setTarget(target);
        mob.setPersistenceRequired();
        if (!level.addFreshEntity(mob) || !mob.isAddedToLevel()) return fail("Entity join denied");
        return new Attempt(mob,"");
    }

    private static void scale(AttributeInstance attribute,double factor) {
        if (attribute != null && factor != 1)
            attribute.addPermanentModifier(new AttributeModifier(Identifier.parse("worldawakened:encounter"),
                    factor-1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
