package net.sprocketgames.worldawakened.mutator;

import java.util.Optional;

import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;

/** Server-side movement, targeting and summon pulses for resolved mutations. */
public final class MobAbilities {
    private static final int MAX_RANGE = 32;
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<MobAbilityState>> STATE =
            WorldAwakenedOwnedCarrierAttachments.ATTACHMENT_TYPES.register("mob_abilities",
                    () -> AttachmentType.builder(MobAbilityState::new).serialize(MobAbilityState.CODEC).build());

    private MobAbilities() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(MobAbilities::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MobAbilities::death);
    }

    static boolean isSpawnFromAbility(Mob mob) {
        return MobSummoning.isChild(mob);
    }

    static MobAbilityState state(Mob mob) {
        return mob.getExistingDataOrNull(STATE);
    }

    record Settings(Identifier entity, TagKey<EntityType<?>> tag, double value) {
        static final Settings NONE = new Settings(null, null, 0);

        static Settings compile(String path, JsonObject parameters) {
            return switch (path) {
                case "reinforcement_summon", "death_spawn" -> {
                    if (parameters.has("entity")) {
                        yield new Settings(Identifier.parse(parameters.get("entity").getAsString()), null, 0);
                    }
                    String tag = parameters.get("entity_tag").getAsString();
                    Identifier id = Identifier.parse(tag.startsWith("#") ? tag.substring(1) : tag);
                    yield new Settings(null, TagKey.create(Registries.ENTITY_TYPE, id), 0);
                }
                case "burst_movement" -> new Settings(null, null, parameters.get("amount").getAsDouble());
                case "summon_cooldown" -> new Settings(null, null, Math.ceil(parameters.get("seconds").getAsDouble() * 20));
                case "summon_cap" -> new Settings(null, null, parameters.get("max").getAsInt());
                default -> NONE;
            };
        }
    }

    static Optional<String> support(Mob target, String path, Settings parameters) {
        return switch (path) {
            case "wall_sense" -> (target instanceof Enemy || target.getType().getCategory() == MobCategory.MONSTER)
                    && target.getAttribute(Attributes.FOLLOW_RANGE) != null
                    ? Optional.empty()
                    : Optional.of("wall_sense requires a hostile mob with follow range");
            case "reinforcement_summon", "death_spawn" ->
                    MobSummoning.resolve(target, parameters).isPresent()
                            ? Optional.empty()
                            : Optional.of("no available summonable non-boss mob for " + parameters);
            case "anti_kite_behavior", "burst_movement", "summon_cap", "summon_cooldown" -> Optional.empty();
            default -> Optional.of("unsupported movement or summon ability: " + path);
        };
    }

    static Optional<String> apply(Mob target, String path, Settings parameters) {
        MobAbilityState state = target.getData(STATE);
        switch (path) {
            case "wall_sense" -> state.wallSense = true;
            case "anti_kite_behavior" -> state.antiKite = true;
            case "burst_movement" -> state.burst = Math.max(state.burst, parameters.value());
            case "summon_cooldown" -> state.intervalTicks = (int) parameters.value();
            case "summon_cap" -> state.cap = (int) parameters.value();
            case "reinforcement_summon", "death_spawn" -> {
                var found = MobSummoning.resolve(target, parameters);
                if (found.isEmpty()) return Optional.of("summon target unavailable: " + parameters);
                Identifier chosen = BuiltInRegistries.ENTITY_TYPE.getKey(found.get());
                if (path.equals("death_spawn")) state.deathSpawn = chosen;
                else state.reinforcement = chosen;
            }
            default -> { return Optional.of("unsupported movement or summon ability: " + path); }
        }
        return Optional.empty();
    }

    private static boolean enabled() {
        return WorldAwakenedFeatureGates.modEnabled() && WorldAwakenedFeatureGates.mutatorsEnabled();
    }

    private static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        int phase = mob.tickCount + mob.getId();
        if (phase % 5 != 0) return;
        MobAbilityState state = state(mob);
        if (state == null || !state.hasActiveAbility() || !mob.isAlive() || mob.isNoAi() || !enabled()) return;
        boolean pursuitPulse = phase % 20 == 0;
        LivingEntity target = mob.getTarget();
        if (target == null && pursuitPulse && state.wallSense) {
            double range = Math.min(MAX_RANGE, mob.getAttributeValue(Attributes.FOLLOW_RANGE));
            if (range > 0) {
                var conditions = TargetingConditions.forCombat().range(range).ignoreLineOfSight()
                        .selector((candidate, world) -> mob.isWithinHome(candidate.blockPosition())
                                && (!(mob instanceof NeutralMob neutral) || neutral.isAngryAt(candidate, world)));
                var nearest = level.getNearestPlayer(conditions, mob);
                if (nearest != null) {
                    mob.setTarget(nearest);
                    target = mob.getTarget(); // Other mods may replace or reject the target.
                }
            }
        }
        if (target == null || target.level() != level || !target.isAlive() || !mob.canAttack(target)
                || mob.isAlliedTo(target) || !mob.isWithinHome(target.blockPosition())
                || mob.distanceToSqr(target) > MAX_RANGE * MAX_RANGE) {
            state.resetPursuit();
            return;
        }

        long now = level.getGameTime();
        if (state.reinforcement != null && state.spawned < state.cap) {
            LivingEntity enemy = target;
            state.tryReinforcement(now, () -> MobSummoning.spawn(level, mob, state.reinforcement, enemy));
        }
        if (mob.isPassenger() || mob.isLeashed()) return;
        if (pursuitPulse && (state.wallSense || state.antiKite)) {
            boolean closingGap = state.antiKite && state.stalled(target.getId(), mob.distanceTo(target));
            if (closingGap || (state.wallSense && mob.getNavigation().isDone() && !mob.getSensing().hasLineOfSight(target))) {
                mob.getNavigation().moveTo(target, closingGap ? 1.45 : 1.0);
            }
        }
        if (state.burst > 0 && now >= state.nextBurst && mob.onGround()) {
            Vec3 impulse = burstImpulse(target.position().subtract(mob.position()), state.burst);
            if (impulse != Vec3.ZERO && mob.getSensing().hasLineOfSight(target)) {
                // A physical impulse, never a teleport or an attack through blocks.
                mob.push(impulse);
                state.nextBurst = now + 80;
            }
        }
    }

    static Vec3 burstImpulse(Vec3 offset, double amount) {
        double distance = offset.horizontalDistanceSqr();
        if (distance < 9 || distance > 144 || Math.abs(offset.y) > 2 || !(amount > 0 && amount <= 2)) {
            return Vec3.ZERO;
        }
        return offset.horizontal().normalize().scale(amount);
    }

    private static void death(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level)) return;
        MobAbilityState state = state(mob);
        if (state == null || !enabled() || ReactiveMoves.replica(mob)) return;
        Identifier type = state.consumeDeathSpawn();
        if (type != null) MobSummoning.spawn(level, mob, type, mob.getTarget());
    }
}
