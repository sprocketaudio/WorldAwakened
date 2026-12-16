package net.sprocketgames.worldawakened.ascension;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance;

/** Server-side hooks. Every decision derives from the current player's reconciled carrier state. */
public final class WorldAwakenedAscensionPassives {
    private record Strike(int attackerId, float health) {}

    // Keys refer only to targets being struck. No player, world or entity references in values.
    private final Map<LivingEntity, Strike> strikes = new WeakHashMap<>();
    private boolean applyingHit;

    WorldAwakenedAscensionPassives() {}

    public static void register(IEventBus bus) {
        var hooks = new WorldAwakenedAscensionPassives();
        bus.addListener(WorldAwakenedAscensionPassives::incoming);
        bus.addListener(EventPriority.LOW, WorldAwakenedAscensionPassives::debuff);
        bus.addListener(WorldAwakenedAscensionPassives::heal);
        bus.addListener(EventPriority.LOW, WorldAwakenedAscensionPassives::critical);
        bus.addListener(EventPriority.LOWEST, WorldAwakenedAscensionPassives::experience);
        bus.addListener(EventPriority.LOWEST, hooks::pre);
        bus.addListener(hooks::post);
    }

    static void incoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) return;
        var state = WorldAwakenedAscensionRewardEffects.passives(player);
        var source = event.getSource();
        if (state == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        double scale = 1 - state.resistance(source.typeHolder());
        if (source.is(DamageTypeTags.IS_FALL)) scale *= 1 - state.bonus("fall_damage_reduction");
        double mutation = state.bonus("mutation_resistance_bonus");
        if (mutation > 0 && source.getEntity() instanceof Mob attacker
                && WorldAwakenedFeatureGates.mutatorsEnabled()
                && attacker.getPersistentData().contains(WorldAwakenedMutationProvenance.WA_MUTATION_IDS)) {
            scale *= 1 - mutation;
        }
        if (scale <= 0) event.setCanceled(true);
        else if (scale < 1) event.setAmount((float)(event.getAmount() * scale));
    }

    static void debuff(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getResult() != MobEffectEvent.Applicable.Result.DEFAULT
                || event.getEffectInstance().getEffect().value().getCategory() != MobEffectCategory.HARMFUL) return;
        double chance = WorldAwakenedAscensionRewardEffects.bonus(player, "debuff_resistance");
        if (chance > 0 && player.getRandom().nextDouble() < chance) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    static void heal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) return;
        double bonus = WorldAwakenedAscensionRewardEffects.bonus(player, "healing_efficiency_bonus");
        if (bonus > 0) event.setAmount((float)Math.min(Float.MAX_VALUE, event.getAmount() * (1 + bonus)));
    }

    static void critical(CriticalHitEvent event) {
        if (!event.isCriticalHit() || !(event.getEntity() instanceof ServerPlayer player)) return;
        double bonus = WorldAwakenedAscensionRewardEffects.bonus(player, "crit_bonus");
        if (bonus > 0) event.setDamageMultiplier((float)(event.getDamageMultiplier() + bonus));
    }

    static void experience(PlayerXpEvent.XpChange event) {
        if (event.getAmount() <= 0 || !(event.getEntity() instanceof ServerPlayer player)) return;
        var state = WorldAwakenedAscensionRewardEffects.passives(player);
        if (state != null) event.setAmount(state.boostedXp(event.getAmount()));
    }

    private static boolean qualifyingStrike(DamageSource source) {
        return source.is(DamageTypeTags.IS_PLAYER_ATTACK) || source.is(DamageTypeTags.IS_MACE_SMASH)
                || (source.is(DamageTypeTags.IS_PROJECTILE) && source.getDirectEntity() instanceof Projectile);
    }

    void pre(LivingDamageEvent.Pre event) {
        if (applyingHit || !(event.getSource().getEntity() instanceof ServerPlayer attacker)
                || attacker == event.getEntity() || !qualifyingStrike(event.getSource())) return;
        var state = WorldAwakenedAscensionRewardEffects.passives(attacker);
        if (state != null && (state.bonus("life_steal_minor") > 0 || !state.hits().isEmpty())) {
            strikes.put(event.getEntity(), new Strike(attacker.getId(), event.getEntity().getHealth()));
        }
    }

    void post(LivingDamageEvent.Post event) {
        if (applyingHit || !(event.getSource().getEntity() instanceof ServerPlayer attacker)
                || !qualifyingStrike(event.getSource())) return;
        var target = event.getEntity();
        var strike = strikes.remove(target);
        if (strike == null || strike.attackerId() != attacker.getId() || !attacker.isAlive()) return;
        float damage = Math.min(strike.health(), event.getHealthDamage());
        if (damage <= 0) return;
        var state = WorldAwakenedAscensionRewardEffects.passives(attacker);
        if (state == null) return;
        applyingHit = true;
        try {
            double steal = state.bonus("life_steal_minor");
            if (steal > 0 && attacker.getHealth() < attacker.getMaxHealth()) attacker.heal((float)(damage * steal));
            for (var hit : state.hits()) {
                if (!target.isAlive()) break;
                if (attacker.getRandom().nextDouble() >= hit.chance()) continue;
                if (hit.effect().value().isInstantenous()) {
                    hit.effect().value().applyInstantenousEffect(attacker.level(), attacker, attacker,
                            target, hit.amplifier(), 1.0);
                } else {
                    target.addEffect(new MobEffectInstance(hit.effect(), hit.duration(), hit.amplifier()), attacker);
                }
            }
        } finally {
            applyingHit = false;
        }
    }
}
