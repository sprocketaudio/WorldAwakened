package net.sprocketgames.worldawakened.mutator;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;

/**
 * Server-only snapshot of a mob's resolved defensive, elemental and reactive abilities.
 * Created only for affected mobs. A reload never changes the abilities of an existing mob.
 */
public record MobCombatTraits(
        float debuffResistance, float projectileResistance, float projectileBonus,
        float aura, float thorns, Element element, List<Resistance> resistances) {
    static final int MAX_RESISTANCES = 8;
    static final int MAX_AURA_TARGETS = 8;
    static final int AURA_INTERVAL = 40;
    static final int AURA_RADIUS = 3;
    static final int AURA_WINDUP = 12;
    private static final EntityTypeTest<net.minecraft.world.entity.Entity, ServerPlayer> PLAYERS =
            EntityTypeTest.forClass(ServerPlayer.class);
    private static final ThreadLocal<Boolean> SECONDARY = new ThreadLocal<>();
    static final MobCombatTraits NONE = new MobCombatTraits(0, 0, 0, 0, 0, Element.NONE, List.of());

    enum Element { NONE, FIRE, FROST, LIGHTNING, POISON }

    record Resistance(Identifier id, boolean tag, float amount) {
        static final Codec<Resistance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Resistance::id),
                Codec.BOOL.fieldOf("tag").forGetter(Resistance::tag),
                Codec.floatRange(0, 1).fieldOf("amount").forGetter(Resistance::amount)
        ).apply(instance, Resistance::new));

        boolean matches(DamageSource source) {
            return tag ? source.is(TagKey.create(Registries.DAMAGE_TYPE, id))
                    : source.is(ResourceKey.create(Registries.DAMAGE_TYPE, id));
        }

        boolean available(Mob target) {
            var types = target.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
            return tag ? types.get(TagKey.create(Registries.DAMAGE_TYPE, id)).filter(entries -> entries.size() > 0).isPresent()
                    : types.containsKey(id);
        }
    }

    static final MapCodec<MobCombatTraits> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.floatRange(0, 1).fieldOf("debuff").forGetter(MobCombatTraits::debuffResistance),
            Codec.floatRange(0, 1).fieldOf("projectile_resistance").forGetter(MobCombatTraits::projectileResistance),
            Codec.floatRange(0, 2).fieldOf("projectile_bonus").forGetter(MobCombatTraits::projectileBonus),
            Codec.floatRange(0, 20).fieldOf("aura").forGetter(MobCombatTraits::aura),
            Codec.floatRange(0, 20).fieldOf("thorns").forGetter(MobCombatTraits::thorns),
            Codec.STRING.comapFlatMap(MobCombatTraits::parseElement, Element::name)
                    .fieldOf("element").forGetter(MobCombatTraits::element),
            Resistance.CODEC.listOf(0, MAX_RESISTANCES).fieldOf("resistances").forGetter(MobCombatTraits::resistances)
    ).apply(instance, MobCombatTraits::new));

    static final DeferredHolder<AttachmentType<?>, AttachmentType<MobCombatTraits>> TYPE =
            WorldAwakenedOwnedCarrierAttachments.ATTACHMENT_TYPES.register("mob_combat_traits",
                    () -> AttachmentType.builder(() -> NONE).serialize(CODEC).build());

    private record Warning(int dueTick, int[] targets) {}

    // Deliberately transient. Never inflict an unannounced pulse when a mob is loaded or changes level.
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Warning>> WARNING =
            WorldAwakenedOwnedCarrierAttachments.ATTACHMENT_TYPES.register("mob_aura_warning",
                    () -> AttachmentType.builder(() -> new Warning(-1, new int[0])).build());

    public static void register() {
        // Initialize the deferred registration on the mod bus before attachment types are frozen.
    }

    private static com.mojang.serialization.DataResult<Element> parseElement(String value) {
        for (Element element : Element.values()) {
            if (element.name().equals(value)) return com.mojang.serialization.DataResult.success(element);
        }
        return com.mojang.serialization.DataResult.error(() -> "Unknown combat element " + value);
    }

    static MobCombatTraits compile(String path, JsonObject parameters) {
        return switch (path) {
            case "debuff_resistance" -> new MobCombatTraits(amount(parameters), 0, 0, 0, 0, Element.NONE, List.of());
            case "projectile_resistance" -> new MobCombatTraits(0, amount(parameters), 0, 0, 0, Element.NONE, List.of());
            case "projectile_modifier" -> new MobCombatTraits(0, 0, amount(parameters), 0, 0, Element.NONE, List.of());
            case "damage_aura" -> new MobCombatTraits(0, 0, 0, amount(parameters), 0, Element.NONE, List.of());
            case "retaliation_thorns" -> new MobCombatTraits(0, 0, 0, 0, amount(parameters), Element.NONE, List.of());
            case "damage_type_resistance" -> {
                String raw = parameters.get("damage_type").getAsString();
                boolean tag = raw.startsWith("#");
                var type = Identifier.parse(tag ? raw.substring(1) : raw);
                yield new MobCombatTraits(0, 0, 0, 0, 0, Element.NONE, List.of(new Resistance(type, tag, amount(parameters))));
            }
            case "fire_package" -> elemental(Element.FIRE);
            case "frost_package" -> elemental(Element.FROST);
            case "lightning_package" -> elemental(Element.LIGHTNING);
            case "poison_package" -> elemental(Element.POISON);
            default -> NONE;
        };
    }

    private static MobCombatTraits elemental(Element element) {
        return new MobCombatTraits(0, 0, 0, 0, 0, element, List.of());
    }

    private static float amount(JsonObject parameters) {
        return parameters.has("amount") ? parameters.get("amount").getAsFloat() : 0.25F;
    }

    Optional<String> support(Mob target) {
        for (Resistance rule : resistances) {
            if (!rule.available(target)) return Optional.of("unavailable damage type or empty tag: " + rule.id());
        }
        return Optional.empty();
    }

    Optional<String> apply(Mob target) {
        MobCombatTraits previous = target.getExistingDataOrNull(TYPE);
        if (previous == null) {
            target.setData(TYPE, this);
            return Optional.empty();
        }
        if (element != Element.NONE && previous.element != Element.NONE) {
            return Optional.of("an elemental package is already active");
        }
        if (resistances.size() + previous.resistances.size() > MAX_RESISTANCES) {
            return Optional.of("damage resistance limit exceeded");
        }
        target.setData(TYPE, previous.merge(this));
        return Optional.empty();
    }

    MobCombatTraits merge(MobCombatTraits addition) {
        var rules = new ArrayList<>(resistances);
        rules.addAll(addition.resistances);
        return new MobCombatTraits(
                Math.min(1, debuffResistance + addition.debuffResistance),
                Math.min(1, projectileResistance + addition.projectileResistance),
                Math.min(2, projectileBonus + addition.projectileBonus),
                Math.min(20, aura + addition.aura),
                Math.min(20, thorns + addition.thorns),
                element == Element.NONE ? addition.element : element, List.copyOf(rules));
    }

    static MobCombatTraits of(LivingEntity entity) {
        if (!(entity instanceof Mob mob)) return NONE;
        MobCombatTraits traits = mob.getExistingDataOrNull(TYPE);
        return traits == null ? NONE : traits;
    }

    static void resistEffect(Mob mob, MobEffectEvent.Applicable event) {
        float chance = of(mob).debuffResistance;
        if (chance <= 0 || event.getResult() != MobEffectEvent.Applicable.Result.DEFAULT) return;
        if (event.getEffectInstance().getEffect().value().getCategory() != MobEffectCategory.HARMFUL) return;
        if (chance >= 1 || mob.getRandom().nextFloat() < chance) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    float incoming(DamageSource source, float damage) {
        if (this == NONE || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return damage;
        float reduction = source.is(DamageTypeTags.IS_PROJECTILE) ? projectileResistance : 0;
        for (Resistance rule : resistances) {
            if (rule.matches(source)) reduction += rule.amount;
        }
        return damage * Math.max(0, 1 - reduction);
    }

    float outgoing(DamageSource source, float damage) {
        if (this == NONE || damage <= 0) return damage;
        double adjusted = source.is(DamageTypeTags.IS_PROJECTILE) ? damage * (1.0D + projectileBonus) : damage;
        if (element == Element.LIGHTNING) adjusted += 2;
        return (float) Math.min(Float.MAX_VALUE, adjusted);
    }

    void onHit(ServerLevel level, Mob attacker, LivingEntity target) {
        if (!target.isAlive()) return;
        switch (element) {
            case FIRE -> target.igniteForSeconds(3);
            case FROST -> {
                boolean authored=WorldAwakenedMutationCombatState.onHitEffects(attacker.getPersistentData()).stream()
                        .anyMatch(effect -> effect.effectId().equals(net.minecraft.resources.Identifier.parse("minecraft:slowness")));
                if(!authored) target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,60,1),attacker);
            }
            case POISON -> target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), attacker);
            case LIGHTNING -> level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(0.5),
                    target.getZ(), 10, 0.25, 0.45, 0.25, 0.07);
            default -> { }
        }
    }

    void retaliate(ServerLevel level, Mob defender, DamageSource source) {
        if (thorns <= 0 || secondary() || !source.isDirect() || source.is(DamageTypes.THORNS)
                || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == defender
                || !attacker.isAlive() || defender.isAlliedTo(attacker)) return;
        secondary(() -> attacker.hurtServer(level, level.damageSources().thorns(defender), thorns));
    }

    static void auraTick(ServerLevel level, Mob mob, int phase) {
        var traits = of(mob);
        if (traits.aura <= 0) return;
        if (phase == 0) traits.warn(level, mob);
        else if (phase == AURA_WINDUP) traits.pulse(level, mob);
    }

    private static boolean isThreat(Mob mob) {
        return mob.isAlive() && !mob.isNoAi()
                && ((mob instanceof Enemy && !(mob instanceof NeutralMob)) || mob.getTarget() instanceof ServerPlayer);
    }

    private static boolean inRange(Mob mob, ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative()
                && player.distanceToSqr(mob) <= AURA_RADIUS * AURA_RADIUS
                && !mob.isAlliedTo(player) && mob.canAttack(player);
    }

    void warn(ServerLevel level, Mob mob) {
        if (aura <= 0 || !isThreat(mob)) return;
        List<ServerPlayer> nearby = new ArrayList<>(MAX_AURA_TARGETS);
        level.getEntities(PLAYERS, mob.getBoundingBox().inflate(AURA_RADIUS),
                player -> inRange(mob, player), nearby, MAX_AURA_TARGETS);
        if (nearby.isEmpty()) return;
        int[] ids = new int[nearby.size()];
        int count = 0;
        for (ServerPlayer player : nearby) {
            if (!mob.hasLineOfSight(player)) continue;
            level.sendParticles(player, ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER, false, true,
                    mob.getX(), mob.getY(0.6), mob.getZ(), 18, 0.45, 0.4, 0.45, 0.06);
            ids[count++] = player.getId();
        }
        if (count > 0) mob.setData(WARNING, new Warning(mob.tickCount + AURA_WINDUP, java.util.Arrays.copyOf(ids, count)));
    }

    void pulse(ServerLevel level, Mob mob) {
        Warning warning = mob.removeData(WARNING);
        if (warning == null || warning.dueTick() != mob.tickCount || aura <= 0 || !isThreat(mob)) return;
        for (int id : warning.targets()) {
            if (!mob.isAlive()) break;
            if (!(level.getEntity(id) instanceof ServerPlayer player)
                    || !inRange(mob, player) || !mob.hasLineOfSight(player)) continue;
            secondary(() -> player.hurtServer(level, level.damageSources().indirectMagic(mob, mob), aura));
        }
    }

    static boolean secondary() {
        return SECONDARY.get() != null;
    }

    /** Reactive damage still receives defensive reductions but never causes another attack or retaliation. */
    static void secondary(Runnable action) {
        if (secondary()) return;
        SECONDARY.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            SECONDARY.remove();
        }
    }
}
