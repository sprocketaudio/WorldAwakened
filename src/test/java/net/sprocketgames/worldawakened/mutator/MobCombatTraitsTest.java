package net.sprocketgames.worldawakened.mutator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.google.gson.JsonParser;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.sprocketgames.worldawakened.mutator.component.WorldAwakenedMutationComponentRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MobCombatTraitsTest {
    @Test
    void attachmentsSurviveSavingAndPreserveIndependentTypedResistances() {
        var traits = trait("fire_package", "{}")
                .merge(trait("damage_type_resistance", "{\"damage_type\":\"minecraft:fall\"}"))
                .merge(trait("damage_type_resistance", "{\"damage_type\":\"#minecraft:is_fire\",\"amount\":0.5}"))
                .merge(trait("damage_aura", "{\"amount\":2}"))
                .merge(trait("retaliation_thorns", "{\"amount\":3}"));
        var codec = MobCombatTraits.CODEC.codec();
        var saved = codec.encodeStart(NbtOps.INSTANCE, traits).getOrThrow();
        var loaded = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        assertEquals(traits, loaded);
        DamageSource source = mock(DamageSource.class);
        assertEquals(8, loaded.incoming(source, 8));
        when(source.is(DamageTypes.FALL)).thenReturn(true);
        assertEquals(6, loaded.incoming(source, 8));
        when(source.is(DamageTypeTags.IS_FIRE)).thenReturn(true);
        assertEquals(2, loaded.incoming(source, 8));
        when(source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)).thenReturn(true);
        assertEquals(8, loaded.incoming(source, 8));
    }

    @Test
    void registeredMobMutationEffectsHaveRuntimeSupportWithNoOrphanGeneratedHelpers() {
        var ids = WorldAwakenedMutationComponentRegistry.registeredIds().stream()
                .filter(id -> id.getNamespace().equals("worldawakened")).toList();
        assertEquals(45, ids.size());
        for (var id : ids) assertTrue(WorldAwakenedMutationComponentRegistry.hasLiveRuntimeHandler(id), id.toString());
        assertFalse(WorldAwakenedMutationComponentRegistry.hasLiveRuntimeHandler(Identifier.parse("other:fire_package")));
        assertFalse(WorldAwakenedMutationComponentRegistry.hasGeneratedRuntimeHandler(Identifier.parse("worldawakened:summon_cap")));
        assertFalse(WorldAwakenedMutationComponentRegistry.hasGeneratedRuntimeHandler(Identifier.parse("worldawakened:summon_cooldown")));
        assertTrue(WorldAwakenedMutationComponentRegistry.hasGeneratedRuntimeHandler(Identifier.parse("worldawakened:reinforcement_summon")));
    }

    @Test
    void projectileModifiersOnlyChangeProjectileHitsAndNeverRestoreZeroDamage() {
        var attacker = trait("projectile_modifier", "{\"mode\":\"default\"}");
        var defender = trait("projectile_resistance", "{\"amount\":0.4}");
        var projectile = mock(DamageSource.class);
        assertEquals(8, attacker.outgoing(projectile, 8));
        assertEquals(8, defender.incoming(projectile, 8));
        when(projectile.is(DamageTypeTags.IS_PROJECTILE)).thenReturn(true);
        assertEquals(10, attacker.outgoing(projectile, 8));
        assertEquals(6, defender.incoming(projectile, attacker.outgoing(projectile, 8)));
        assertEquals(0, defender.merge(defender).merge(defender).incoming(projectile, 8));
        var lightning = trait("lightning_package", "{}");
        assertEquals(0, lightning.outgoing(projectile, 0));
        assertEquals(10, lightning.outgoing(projectile, 8));
    }

    @Test
    void elementalEffectsApplyOnlyToLivingTargets() {
        var level = mock(ServerLevel.class);
        Mob mob = mock(Mob.class);
        var victim = mock(LivingEntity.class);
        var fire = trait("fire_package", "{}");
        fire.onHit(level, mob, victim);
        verify(victim, never()).igniteForSeconds(anyFloat());
        when(victim.isAlive()).thenReturn(true);
        fire.onHit(level, mob, victim);
        verify(victim).igniteForSeconds(3F);
        when(mob.getPersistentData()).thenReturn(new net.minecraft.nbt.CompoundTag());
        trait("frost_package", "{}").onHit(level, mob, victim);
        trait("poison_package", "{}").onHit(level, mob, victim);
        var effects = ArgumentCaptor.forClass(MobEffectInstance.class);
        verify(victim, times(2)).addEffect(effects.capture(), eq(mob));
        var slow = effects.getAllValues().getFirst();
        assertEquals(MobEffects.SLOWNESS, slow.getEffect());
        assertEquals(1, slow.getAmplifier());
        assertEquals(60, slow.getDuration());
        var poison = effects.getAllValues().getLast();
        assertEquals(MobEffects.POISON, poison.getEffect());
        assertEquals(80, poison.getDuration());
    }

    @Test
    void debuffImmunityRespectsExplicitOverridesAndDoesNotBlockHealing() {
        Mob mob = mock(Mob.class);
        when(mob.getExistingDataOrNull(MobCombatTraits.TYPE)).thenReturn(trait("debuff_resistance", "{\"amount\":1}"));
        var harm = new MobEffectEvent.Applicable(mob, new MobEffectInstance(MobEffects.POISON), null);
        var heal = new MobEffectEvent.Applicable(mob, new MobEffectInstance(MobEffects.REGENERATION), null);
        MobCombatTraits.resistEffect(mob, harm);
        MobCombatTraits.resistEffect(mob, heal);
        assertEquals(MobEffectEvent.Applicable.Result.DO_NOT_APPLY, harm.getResult());
        assertEquals(MobEffectEvent.Applicable.Result.DEFAULT, heal.getResult());
        harm.setResult(MobEffectEvent.Applicable.Result.APPLY);
        MobCombatTraits.resistEffect(mob, harm);
        assertEquals(MobEffectEvent.Applicable.Result.APPLY, harm.getResult());
    }

    @Test
    void traitApplicationMergesWithCapsAndNeverOverwritesAnElement() {
        var mob = mock(Mob.class);
        AtomicReference<MobCombatTraits> attached = new AtomicReference<>();
        when(mob.getExistingDataOrNull(MobCombatTraits.TYPE)).thenAnswer(invocation -> attached.get());
        doAnswer(invocation -> attached.getAndSet(invocation.getArgument(1)))
                .when(mob).setData(eq(MobCombatTraits.TYPE), any(MobCombatTraits.class));
        assertTrue(trait("fire_package", "{}").apply(mob).isEmpty());
        assertTrue(trait("poison_package", "{}").apply(mob).isPresent());
        assertEquals(MobCombatTraits.Element.FIRE, attached.get().element());
        for (int i = 0; i < MobCombatTraits.MAX_RESISTANCES; i++) {
            assertTrue(trait("damage_type_resistance", "{\"damage_type\":\"minecraft:fall\"}").apply(mob).isEmpty());
            assertTrue(trait("retaliation_thorns", "{\"amount\":6}").apply(mob).isEmpty());
            assertTrue(trait("damage_aura", "{\"amount\":5}").apply(mob).isEmpty());
        }
        assertTrue(trait("damage_type_resistance", "{\"damage_type\":\"minecraft:fall\"}").apply(mob).isPresent());
        assertEquals(20, attached.get().aura());
        assertEquals(20, attached.get().thorns());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void auraRequiresWarningAndChecksRangeAndVisibilityAgainBeforeDamage() {
        var level = mock(ServerLevel.class);
        var mob = mock(Zombie.class);
        var player = mock(ServerPlayer.class);
        var magic = mock(DamageSource.class);
        var sources = mock(DamageSources.class);
        when(level.damageSources()).thenReturn(sources);
        when(sources.indirectMagic(mob, mob)).thenReturn(magic);
        when(mob.getBoundingBox()).thenReturn(new AABB(0, 0, 0, 1, 2, 1));
        when(mob.isAlive()).thenReturn(true);
        when(player.isAlive()).thenReturn(true);
        when(player.getId()).thenReturn(15);
        when(level.getEntity(15)).thenReturn(player);
        when(mob.hasLineOfSight(player)).thenReturn(true);
        when(mob.canAttack(player)).thenReturn(true);
        doAnswer(call -> {
            call.<List<ServerPlayer>>getArgument(3).add(player);
            return null;
        }).when(level).getEntities(any(), any(), any(), any(), eq(MobCombatTraits.MAX_AURA_TARGETS));
        var warning = new AtomicReference<>();
        doAnswer(call -> warning.getAndSet(call.getArgument(1))).when(mob).setData(any(Supplier.class), any());
        doAnswer(call -> warning.getAndSet(null)).when(mob).removeData(any(Supplier.class));
        var aura = trait("damage_aura", "{\"amount\":2}");
        aura.pulse(level, mob);
        aura.warn(level, mob);
        mob.tickCount += MobCombatTraits.AURA_WINDUP;
        when(player.distanceToSqr(mob)).thenReturn(25.0);
        aura.pulse(level, mob);
        when(player.distanceToSqr(mob)).thenReturn(1.0);
        aura.warn(level, mob);
        mob.tickCount += MobCombatTraits.AURA_WINDUP;
        when(mob.hasLineOfSight(player)).thenReturn(false);
        aura.pulse(level, mob);
        when(mob.hasLineOfSight(player)).thenReturn(true);
        aura.warn(level, mob);
        verify(player, never()).hurtServer(any(), any(), anyFloat());
        mob.tickCount += MobCombatTraits.AURA_WINDUP;
        aura.pulse(level, mob);
        aura.pulse(level, mob);
        verify(player, times(1)).hurtServer(level, magic, 2);
    }

    @Test
    void secondaryDamageCannotRecursivelyTriggerAndGuardClearsOnException() {
        var calls = new AtomicInteger();
        MobCombatTraits.secondary(() -> {
            assertTrue(MobCombatTraits.secondary());
            calls.incrementAndGet();
            MobCombatTraits.secondary(calls::incrementAndGet);
        });
        assertEquals(1, calls.get());
        assertThrows(IllegalArgumentException.class,
                () -> MobCombatTraits.secondary(() -> { throw new IllegalArgumentException("test"); }));
        assertFalse(MobCombatTraits.secondary());
    }

    private static MobCombatTraits trait(String path, String json) {
        return MobCombatTraits.compile(path, JsonParser.parseString(json).getAsJsonObject());
    }
}
