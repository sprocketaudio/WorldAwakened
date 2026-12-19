package net.sprocketgames.worldawakened.mutator;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.EventHooks;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
import net.sprocketgames.worldawakened.mutator.component.WorldAwakenedMutationComponentRegistry;
import net.sprocketgames.worldawakened.spawning.selector.WorldAwakenedEntityContextView;

/** Bounded placement shared by a caster pulse and a single use death spawn. */
final class MobSummoning {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ThreadLocal<Integer> PARENT_DEPTH = new ThreadLocal<>();
    private static final int[] RING_X = { 2, 2, 0, -2, -2, -2, 0, 2 };
    private static final int[] RING_Z = { 0, 2, 2, 2, 0, -2, -2, -2 };
    private static final int[] HEIGHTS = { 0, 1, -1 };
    private static final int MAX_TAG_ATTEMPTS = 16;

    private MobSummoning() {}

    static boolean isChild(Mob mob) {
        Integer depth = PARENT_DEPTH.get();
        if (depth != null) {
            // Also mark passengers and any nested spawns from another mod's finalize hook.
            if (!ReactiveMoves.replica(mob)) WorldAwakenedMutationProvenance.markMutatorSpawnOrigin(mob.getPersistentData(), depth);
            return true;
        }
        return WorldAwakenedMutationProvenance.isRecursionBlocked(mob.getPersistentData());
    }

    static Optional<EntityType<?>> resolve(Mob owner, MobAbilities.Settings parameters) {
        if (parameters.entity() != null) {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(parameters.entity()).filter(type -> allowed(owner, type));
        }
        if (parameters.tag() == null) return Optional.empty();
        var found = BuiltInRegistries.ENTITY_TYPE.get(parameters.tag());
        if (found.isEmpty() || !found.get().isBound() || found.get().size() == 0) return Optional.empty();
        var types = found.get();
        // Previewing a candidate cannot consume the level's gameplay RNG.
        int start = Math.floorMod(owner.getUUID().hashCode(), types.size());
        for (int i = 0; i < Math.min(types.size(), MAX_TAG_ATTEMPTS); i++) {
            EntityType<?> candidate = types.get((start + i) % types.size()).value();
            if (allowed(owner, candidate)) return Optional.of(candidate);
        }
        return Optional.empty();
    }

    private static boolean allowed(Mob owner, EntityType<?> type) {
        return WorldAwakenedMutationComponentRegistry.validSummonType(type)
                && type.isEnabled(owner.level().enabledFeatures())
                && !type.builtInRegistryHolder().is(Tags.EntityTypes.BOSSES)
                && !WorldAwakenedMod.DATAPACK_SERVICE.currentSnapshot().data().bossClassifier().isBoss(new Candidate(type));
    }

    private record Candidate(EntityType<?> type) implements WorldAwakenedEntityContextView {
        @Override public Identifier entityId() { return BuiltInRegistries.ENTITY_TYPE.getKey(type); }
        @Override public String mobCategory() { return type.getCategory().getName(); }
        @Override public Set<Identifier> entityTags() {
            return type.builtInRegistryHolder().tags().map(tag -> tag.location()).collect(Collectors.toUnmodifiableSet());
        }
    }

    static boolean spawn(ServerLevel level, Mob owner, Identifier id, LivingEntity target) {
        if (PARENT_DEPTH.get() != null || isChild(owner) || !level.getGameRules().get(GameRules.SPAWN_MOBS)) return false;
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || !allowed(owner, type) || (!type.getCategory().isFriendly() && !level.isSpawningMonsters())) {
            return false;
        }
        int depth = WorldAwakenedMutationProvenance.mutationDepth(owner.getPersistentData());
        PARENT_DEPTH.set(depth);
        try {
            if (!(type.create(level, EntitySpawnReason.REINFORCEMENT) instanceof Mob child)) return false;
            WorldAwakenedMutationProvenance.markMutatorSpawnOrigin(child.getPersistentData(), depth);
            if (!place(level, owner, child)) return false;
            EventHooks.finalizeMobSpawn(child, level, level.getCurrentDifficultyAt(child.blockPosition()),
                    EntitySpawnReason.REINFORCEMENT, null);
            if (child.isSpawnCancelled() || child.isRemoved() || !safe(level, child)) return false;
            if (target != null && target.level() == level && target.isAlive()
                    && !child.isAlliedTo(target) && child.canAttack(target)) {
                child.setTarget(target);
            }
            return level.tryAddFreshEntityWithPassengers(child) && child.isAddedToLevel();
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not summon {} from {}. Check the entity's spawn implementation and mutation target",
                    id, owner.getType(), failure);
            return false;
        } finally {
            PARENT_DEPTH.remove();
        }
    }

    static boolean replica(ServerLevel level, Mob owner, double size, double health, double chance) {
        if (PARENT_DEPTH.get()!=null || isChild(owner) || ReactiveMoves.replica(owner)
                || !level.getGameRules().get(GameRules.SPAWN_MOBS) || !allowed(owner,owner.getType())
                || !level.isSpawningMonsters()) return false;
        if (level.getEntitiesOfClass(Mob.class,owner.getBoundingBox().inflate(16),ReactiveMoves::replica).size()>=16) return false;
        PARENT_DEPTH.set(0);
        Mob child=null;
        try {
            if (!(owner.getType().create(level,EntitySpawnReason.REINFORCEMENT) instanceof Mob fresh)) return false;
            child=fresh;
            child.getPersistentData().putBoolean("worldawakened:replica",true);
            child.getPersistentData().putDouble("worldawakened:replica_chance",chance);
            EventHooks.finalizeMobSpawn(child,level,level.getCurrentDifficultyAt(owner.blockPosition()),EntitySpawnReason.REINFORCEMENT,null);
            if(child.isSpawnCancelled() || child.isRemoved() || child.isPassenger() || child.isVehicle()) return false;
            for(var slot:net.minecraft.world.entity.EquipmentSlot.values()) {
                child.setItemSlot(slot,owner.getItemBySlot(slot).copy());
                child.setDropChance(slot,0);
            }
            child.setCanPickUpLoot(false);
            var scale=child.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
            var max=child.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if(scale==null || max==null) return false;
            scale.setBaseValue(owner.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE)*size);
            max.setBaseValue(Math.max(1,max.getBaseValue()*health));
            child.setHealth(child.getMaxHealth());
            if(!place(level,owner,child) || !safe(level,child)) { LOGGER.debug("Replica placement denied for {}",owner.getType()); return false; }
            // Finalization may spawn nested entities. Keep those blocked, then run this fresh entity once.
        } finally {
            PARENT_DEPTH.remove();
        }
        if(child==null) return false;
        var tag=child.getPersistentData();
        tag.remove(WorldAwakenedMutationProvenance.WA_MUTATION_IDS);
        // The finalization hook can mark WA origin while the guard is active. A fresh copy has no inherited mutations.
        tag.remove(WorldAwakenedMutationProvenance.WA_MUTATION_DEPTH);
        WorldAwakenedMod.MUTATOR_SERVICE.onMobSpawn(level,child,WorldAwakenedMobSpawnOrigin.SUMMONED);
        var max=child.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if(max!=null) child.setHealth(child.getMaxHealth());
        if(owner.getTarget()!=null && child.canAttack(owner.getTarget())) child.setTarget(owner.getTarget());
        return level.tryAddFreshEntityWithPassengers(child) && child.isAddedToLevel();
    }

    private static boolean place(ServerLevel level, Mob owner, Mob child) {
        int start = owner.getRandom().nextInt(RING_X.length);
        BlockPos center = owner.blockPosition();
        for (int n = 0; n < RING_X.length; n++) {
            int i = (start + n) % RING_X.length;
            for (int dy : HEIGHTS) {
                BlockPos pos = center.offset(RING_X[i], dy, RING_Z[i]);
                if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                        || !level.hasChunkAt(pos) || !SpawnPlacements.isSpawnPositionOk(child.getType(), level, pos)) {
                    continue;
                }
                child.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, owner.getYRot(), 0);
                if (safe(level, child)
                        && EventHooks.checkSpawnPosition(child, level, EntitySpawnReason.REINFORCEMENT)) return true;
            }
        }
        return false;
    }

    private static boolean safe(ServerLevel level, Mob child) {
        var box = child.getBoundingBox();
        var low = BlockPos.containing(box.minX, box.minY, box.minZ);
        var high = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        return level.getWorldBorder().isWithinBounds(box)
                && !level.isOutsideBuildHeight(low) && !level.isOutsideBuildHeight(high)
                && level.hasChunksAt(low, high) && level.noCollision(child, box);
    }
}
