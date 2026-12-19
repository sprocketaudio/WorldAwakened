package net.sprocketgames.worldawakened.mutator;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.network.WorldAwakenedNetwork;

public final class WorldAwakenedMutatorEventHandlers {
    public static void penetration(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof net.minecraft.world.entity.Mob attacker)
                || attacker.level().isClientSide() || !WorldAwakenedFeatureGates.modEnabled()
                || !WorldAwakenedFeatureGates.mutatorsEnabled()) return;
        var data = attacker.getPersistentData();
        float armor = data.getFloatOr("worldawakened:armor_penetration", 0F);
        float protection = data.getFloatOr("worldawakened:protection_penetration", 0F);
        if (armor > 0) event.addReductionModifier(Reduction.ARMOR, (container, reduction) -> reduction * (1 - armor));
        if (protection > 0) event.addReductionModifier(Reduction.ENCHANTMENTS, (container, reduction) -> reduction * (1 - protection));
    }

    private static final ThreadLocal<Boolean> DEATH_EXPLOSION_ACTIVE = ThreadLocal.withInitial(() -> false);
    private final WorldAwakenedMutatorService mutatorService;
    private final Map<LivingEntity, Float> preDamageHealth = Collections.synchronizedMap(new WeakHashMap<>());

    public WorldAwakenedMutatorEventHandlers(WorldAwakenedMutatorService mutatorService) {
        this.mutatorService = mutatorService;
    }

    public void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (!WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.mutatorsEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || MobAbilities.isSpawnFromAbility(mob)) {
            return;
        }
        WorldAwakenedMutationProvenance.markPendingSpawnOrigin(
                mob.getPersistentData(),
                WorldAwakenedMobSpawnOrigin.fromEntitySpawnReason(event.getSpawnType()));
    }

    public void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel && event.getEntity() instanceof Mob saved
                && WorldAwakenedMutationProvenance.hasMutations(saved.getPersistentData())) saved.setCustomNameVisible(false);
        if (!WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.mutatorsEnabled()) {
            return;
        }
        if (event.isCanceled()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || !mob.isAlive() || MobAbilities.isSpawnFromAbility(mob)) {
            return;
        }
        if (!event.loadedFromDisk()) {
            WorldAwakenedMobSpawnOrigin spawnOrigin =
                    WorldAwakenedMutationProvenance.consumePendingSpawnOrigin(mob.getPersistentData());
            mutatorService.onMobSpawn(level, mob, spawnOrigin);
        } else {
            MobParticles.refresh(mob);
        }
        if (mob.getPersistentData().contains(WorldAwakenedMutationProvenance.WA_MUTATION_IDS)) {
            mutatorService.reconcileMutationName(mob);
        }
        // StartTracking sends the style once to each actual observer.
    }

    public void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        if (WorldAwakenedFeatureGates.modEnabled() && WorldAwakenedFeatureGates.mutatorsEnabled()) ReactiveMoves.tick(level,mob);
        int phase = Math.floorMod(mob.tickCount + mob.getId(), MobCombatTraits.AURA_INTERVAL);
        boolean pulse = phase == 0 || phase == MobCombatTraits.AURA_WINDUP;
        boolean particles = mob.hasData(MobParticles.TYPE);
        if ((!particles && !pulse) || !mob.isAlive() || !WorldAwakenedFeatureGates.modEnabled()
                || !WorldAwakenedFeatureGates.mutatorsEnabled()) return;
        if (particles) mutatorService.onMobTick(level, mob);
        if (pulse) MobCombatTraits.auraTick(level, mob, phase);
    }

    public void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel
                && WorldAwakenedFeatureGates.modEnabled() && WorldAwakenedFeatureGates.mutatorsEnabled()) {
            MobCombatTraits.resistEffect(mob, event);
        }
    }

    public void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel) || event.getNewDamage() <= 0
                || !WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.mutatorsEnabled()) return;
        DamageSource source = event.getSource();
        Mob attacker = attackingMob(source);
        float damage = event.getNewDamage();
        if (attacker != null && attacker != target && attacker.isAlive() && !MobCombatTraits.secondary()
                && !DEATH_EXPLOSION_ACTIVE.get() && !source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) {
            damage = MobCombatTraits.of(attacker).outgoing(source, damage);
            if (WorldAwakenedMutationCombatState.hasDamageDealtAbility(attacker.getPersistentData())) {
                preDamageHealth.put(target, Math.max(0.0F, target.getHealth()));
            }
        }
        damage = MobCombatTraits.of(target).incoming(source, damage);
        if (damage != event.getNewDamage()) event.setNewDamage(damage);
    }

    public void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (MobCombatTraits.secondary() || DEATH_EXPLOSION_ACTIVE.get()) return;
        Float healthBeforeDamage = preDamageHealth.remove(target);
        if (!(target.level() instanceof ServerLevel level) || !(event.getHealthDamage() > 0)
                || !WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.mutatorsEnabled()) return;
        DamageSource source = event.getSource();
        if (source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) return;
        net.sprocketgames.worldawakened.progression.FieldNotes.combat(target,source);
        Mob attacker = attackingMob(source);
        if (attacker != null && attacker != target && attacker.isAlive()) {
            MobCombatTraits.of(attacker).onHit(level, attacker, target);
            if (WorldAwakenedMutationCombatState.hasDamageDealtAbility(attacker.getPersistentData())) {
                mutatorService.onMobDamageDealt(attacker, target, creditedDamage(event.getHealthDamage(), healthBeforeDamage));
            }
        }
        if (target instanceof Mob defender) {
            MobCombatTraits.of(defender).retaliate(level, defender, source);
        }
    }

    static float creditedDamage(float finalDamage, Float healthBeforeDamage) {
        float nonNegativeDamage = Math.max(0.0F, finalDamage);
        return healthBeforeDamage == null
                ? nonNegativeDamage
                : Math.min(nonNegativeDamage, Math.max(0.0F, healthBeforeDamage));
    }

    static Mob attackingMob(DamageSource source) {
        return source.getEntity() instanceof Mob mob ? mob : null;
    }

    public void onLivingDeath(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof Mob source) BarbedVolley.cancel(source);
        if (!event.isCanceled() && event.getEntity() instanceof Mob dying && dying.level() instanceof ServerLevel world && WorldAwakenedFeatureGates.modEnabled() && WorldAwakenedFeatureGates.mutatorsEnabled()) ReactiveMoves.death(world,dying);
        if (!WorldAwakenedFeatureGates.modEnabled()
                || !WorldAwakenedFeatureGates.mutatorsEnabled()
                || event.isCanceled()
                || DEATH_EXPLOSION_ACTIVE.get()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        var power = mutatorService.consumeDeathExplosionPower(mob);
        if (power.isEmpty()) {
            return;
        }
        runWithDeathExplosionGuard(
                () -> level.explode(mob, mob.getX(), mob.getY(), mob.getZ(), (float) power.getAsDouble(), Level.ExplosionInteraction.NONE));
    }

    public void onEntityLeaveLevel(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel) BarbedVolley.cancel(mob);
    }

    public void onEntityTeleport(net.neoforged.neoforge.event.entity.EntityTeleportEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof Mob mob) BarbedVolley.cancel(mob);
    }

    static boolean runWithDeathExplosionGuard(Runnable explosion) {
        if (DEATH_EXPLOSION_ACTIVE.get()) {
            return false;
        }
        DEATH_EXPLOSION_ACTIVE.set(true);
        try {
            explosion.run();
            return true;
        } finally {
            DEATH_EXPLOSION_ACTIVE.remove();
        }
    }

    public void onPlayerStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(event.getTarget() instanceof Mob mob) || !mob.isAlive()) {
            return;
        }
        if (WorldAwakenedMutationProvenance.hasMutations(mob.getPersistentData()))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, WorldAwakenedNetwork.mutationNameplate(mob));
        if (!WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.mutatorsEnabled()) return;
        if (!WorldAwakenedGlowStyleState.readAll(mob.getPersistentData()).isEmpty()) {
            WorldAwakenedNetwork.sendGlowStyleState(player, mob);
        }
    }
}
