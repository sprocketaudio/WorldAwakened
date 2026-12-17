package net.sprocketgames.worldawakened.ascension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentRegistry;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentType;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentValidation;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierState;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.data.definition.AscensionComponentDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;

class AscensionPassiveStateTest {
    private final ServerPlayer player = mock(ServerPlayer.class);
    private final AscensionPassiveState state = new AscensionPassiveState();

    private static Identifier id(String type) {
        return Identifier.fromNamespaceAndPath("worldawakened", type);
    }

    private static AscensionComponentDefinition component(String type, String parameters) {
        return AscensionComponentDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"type":"%s","parameters":%s}
                """.formatted(type, parameters))).getOrThrow();
    }

    private void grant(String path, String params) {
        var value = component("worldawakened:" + path, params);
        assertTrue(WorldAwakenedAscensionComponentValidation.validate(List.of(value)).issues().isEmpty(), path);
        assertTrue(state.project(player, id(path), value).isEmpty());
    }

    @Test
    void everyBuiltInHasAHandlerButMatchingPathsInOtherNamespacesCannotBorrowIt() {
        var ids = WorldAwakenedAscensionComponentRegistry.registeredIds().stream()
                .filter(type -> type.getNamespace().equals("worldawakened")).toList();
        assertEquals(30, ids.size());
        for (var id : ids) {
            assertTrue(WorldAwakenedAscensionRewardEffects.hasLiveRuntimeHandler(id), id.toString());
            assertFalse(WorldAwakenedAscensionRewardEffects.hasLiveRuntimeHandler(
                    Identifier.fromNamespaceAndPath("other", id.getPath())));
        }
        Identifier other = Identifier.parse("other:xp_gain_bonus");
        WorldAwakenedAscensionComponentRegistry.register(new WorldAwakenedAscensionComponentType(
                other, false, false, Set.of(), params -> Optional.empty()));
        var result = WorldAwakenedAscensionComponentValidation.validate(List.of(
                component(other.toString(), "{}"), component("worldawakened:elite_detection", "{}")));
        assertTrue(result.issues().stream().anyMatch(issue ->
                issue.kind() == WorldAwakenedAscensionComponentValidation.IssueKind.NO_RUNTIME_RESULT));
    }

    @Test
    void rejectsInvalidValuesAndUnresolvableEffects() {
        Map<String, List<String>> invalid = Map.of(
                "crit_bonus", List.of("{}", "{\"amount\":0}", "{\"amount\":1.01}", "{\"amount\":\"0.5\"}"),
                "extra_revival_buffer", List.of("{\"amount\":21}"),
                "loot_detection", List.of("{\"amount\":5}"),
                "damage_type_resistance", List.of("{\"damage_type\":\"#\"}", "{\"damage_type\":1}",
                        "{\"damage_type\":\"minecraft:lava\",\"amount\":2}"),
                "on_hit_effect_passive", List.of("{\"effect\":\"unknown:missing\"}",
                        "{\"effect\":\"minecraft:slowness\",\"duration_ticks\":1.5}",
                        "{\"effect\":\"minecraft:poison\",\"chance\":0}",
                        "{\"effect\":\"minecraft:poison\",\"amount\":\"invalid\"}",
                        "{\"effect\":\"minecraft:instant_damage\",\"amplifier\":31}"));
        invalid.forEach((type, cases) -> cases.forEach(parameters -> {
            var value = component("worldawakened:" + type, parameters);
            assertFalse(WorldAwakenedAscensionComponentValidation.validate(List.of(value)).issues().isEmpty(), type + parameters);
            assertEquals(0, AscensionPresentation.effect(value).polarity());
        }));
    }

    @Test
    void projectionIsIdempotentAndAppliesOnlyUnsuppressedComponents() {
        var reward = AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"id":"demo:training","display_name":"Training","components":[
                  {"type":"worldawakened:step_height_bonus","parameters":{"amount":0.25}},
                  {"type":"worldawakened:life_steal_minor","parameters":{"amount":0.3}},
                  {"type":"worldawakened:elite_detection"},
                  {"type":"worldawakened:loot_detection","enabled":false}]}
                """)).getOrThrow();
        var carriers = new WorldAwakenedOwnedCarrierState();
        var step = new AttributeInstance(Attributes.STEP_HEIGHT, value -> {});
        double before = step.getValue();
        when(player.getAttribute(Attributes.STEP_HEIGHT)).thenReturn(step);
        when(player.getData(WorldAwakenedOwnedCarrierAttachments.ACTIVE_CARRIERS)).thenReturn(carriers);
        when(player.getData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)).thenReturn(state);
        var effects = new WorldAwakenedAscensionRewardEffects();
        var suppressed = Set.of("2|worldawakened:elite_detection");
        effects.apply(player, reward, suppressed);
        effects.apply(player, reward, suppressed);
        assertEquals(before + 0.25, step.getValue());
        assertEquals(0.3, state.bonus("life_steal_minor"));
        assertEquals(0, state.bonus("elite_detection"));
        assertEquals(0, state.bonus("loot_detection"));
        assertEquals(Map.of(id("ascension/demo/training/1"), id("life_steal_minor")), carriers.snapshot());
        when(player.hasData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)).thenReturn(true);
        effects.clear(player);
        verify(player).removeData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS);
        assertTrue(carriers.snapshot().isEmpty());
        assertEquals(before, step.getValue());
    }

    @Test
    void registeredModifiersStackByOperationAndCleanUpOnlyOwnedKeys() {
        var reward = AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"id":"demo:reach","display_name":"Reach","components":[
                  {"type":"worldawakened:attribute_modifier","parameters":{"attribute":"minecraft:block_interaction_range","amount":1.5}},
                  {"type":"worldawakened:attribute_modifier","parameters":{"attribute":"minecraft:block_interaction_range","operation":"add_multiplied_base","amount":0.1}},
                  {"type":"worldawakened:attribute_modifier","parameters":{"attribute":"minecraft:block_interaction_range","operation":"add_multiplied_total","amount":0.2}},
                  {"type":"worldawakened:attribute_modifier","parameters":{"attribute":"minecraft:block_interaction_range","operation":"add_multiplied_total","amount":0.1}}]}
                """)).getOrThrow();
        assertTrue(WorldAwakenedAscensionComponentValidation.validate(reward.components()).issues().isEmpty());
        var attr = Attributes.BLOCK_INTERACTION_RANGE;
        var range = new AttributeInstance(attr,v -> {});
        range.setBaseValue(4.5);
        range.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                Identifier.parse("other:reach"),0.5,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        when(player.getAttribute(attr)).thenReturn(range);
        when(player.getData(WorldAwakenedOwnedCarrierAttachments.ACTIVE_CARRIERS)).thenReturn(new WorldAwakenedOwnedCarrierState());
        when(player.getData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)).thenReturn(state);
        when(player.getExistingDataOrNull(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)).thenReturn(state);
        var effects = new WorldAwakenedAscensionRewardEffects();
        effects.apply(player,reward,Set.of());
        effects.apply(player,reward,Set.of());
        assertEquals(9.438,range.getValue(),1e-9);
        assertEquals(5,range.getModifiers().size());
        assertEquals(4,AscensionPresentation.choice(reward,"","",-1).effects().size());
        try (var gates = mockStatic(WorldAwakenedFeatureGates.class)) {
            gates.when(WorldAwakenedFeatureGates::modEnabled).thenReturn(true);
            gates.when(WorldAwakenedFeatureGates::ascensionEnabled).thenReturn(true);
            var rows = WorldAwakenedAscensionRewardEffects.attributeBonuses(player);
            assertEquals(3,rows.size());
            assertTrue(rows.stream().anyMatch(row -> row.text().toString().contains("+32%")));
        }
        effects.clear(player);
        assertEquals(5,range.getValue());
        effects.apply(player,reward,Set.of("0|worldawakened:attribute_modifier"));
        assertEquals(7.26,range.getValue(),1e-9);
        effects.clear(player);
        assertEquals(1,range.getModifiers().size());
    }

    @Test
    void invalidAttributesFailClosedAndDisplayFormattingDoesNotRescaleTheModifier() {
        for (String params : List.of("{}", "{\"attribute\":\"missing:magic\",\"amount\":1}",
                "{\"attribute\":\"minecraft:luck\",\"amount\":0}",
                "{\"attribute\":\"minecraft:luck\",\"operation\":\"typo\",\"amount\":1}",
                "{\"attribute\":\"minecraft:luck\",\"format\":\"bad\",\"amount\":1}")) {
            var bad = component("worldawakened:attribute_modifier",params);
            assertFalse(WorldAwakenedAscensionComponentValidation.validate(List.of(bad)).issues().isEmpty());
            assertEquals(0,AscensionPresentation.effect(bad).polarity());
        }
        var value = component("worldawakened:attribute_modifier","""
                {"attribute":"minecraft:luck","amount":-0.05,"format":"percent","label":"demo.luck"}
                """);
        var effect = AscensionPresentation.effect(value);
        assertEquals("-5%",effect.value());
        assertEquals(-1,effect.polarity());
        assertTrue(effect.label().toString().contains("demo.luck"));
        assertEquals(-0.05,value.parameters().get("amount").getAsDouble());
    }

    @Test
    void smallXpGrantsRetainFractionsAndNeverModifyCosts() {
        grant("xp_gain_bonus", "{\"amount\":0.1}");
        for (int i = 0; i < 9; i++) assertEquals(1, state.boostedXp(1));
        assertEquals(-40, state.boostedXp(-40));
        assertEquals(0, state.boostedXp(0));
        assertEquals(2, state.boostedXp(1));
        assertEquals(110, state.boostedXp(100));
        assertEquals(Integer.MAX_VALUE, state.boostedXp(Integer.MAX_VALUE));
    }

    @Test
    void playerEventsRespectActivationAndNeverOverrideBypassOrBeneficialEffects() {
        grant("crit_bonus", "{\"amount\":0.2}");
        grant("fall_damage_reduction", "{\"amount\":0.25}");
        grant("healing_efficiency_bonus", "{\"amount\":0.2}");
        grant("debuff_resistance", "{\"amount\":1.0}");
        when(player.getExistingDataOrNull(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)).thenReturn(state);
        when(player.getRandom()).thenReturn(RandomSource.create(1));
        try (var gates = mockStatic(WorldAwakenedFeatureGates.class)) {
            gates.when(WorldAwakenedFeatureGates::ascensionEnabled).thenReturn(true);
            gates.when(WorldAwakenedFeatureGates::modEnabled).thenReturn(true);
            var crit = new CriticalHitEvent(player, mock(LivingEntity.class), 1.5F, true);
            WorldAwakenedAscensionPassives.critical(crit);
            assertEquals(1.7F, crit.getDamageMultiplier());
            var attack = new CriticalHitEvent(player, mock(LivingEntity.class), 1, false);
            WorldAwakenedAscensionPassives.critical(attack);
            assertEquals(1, attack.getDamageMultiplier());
            var heal = new LivingHealEvent(player, 5);
            WorldAwakenedAscensionPassives.heal(heal);
            assertEquals(6, heal.getAmount());
            var source = mock(DamageSource.class);
            when(source.is(DamageTypeTags.IS_FALL)).thenReturn(true);
            var incoming = new LivingIncomingDamageEvent(player, new DamageContainer(source, 8));
            WorldAwakenedAscensionPassives.incoming(incoming);
            assertEquals(6, incoming.getAmount());
            when(source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)).thenReturn(true);
            WorldAwakenedAscensionPassives.incoming(incoming);
            assertEquals(6, incoming.getAmount());
            var poison = new MobEffectEvent.Applicable(player, new MobEffectInstance(MobEffects.POISON), null);
            WorldAwakenedAscensionPassives.debuff(poison);
            assertEquals(MobEffectEvent.Applicable.Result.DO_NOT_APPLY, poison.getResult());
            var speed = new MobEffectEvent.Applicable(player, new MobEffectInstance(MobEffects.SPEED), null);
            WorldAwakenedAscensionPassives.debuff(speed);
            assertEquals(MobEffectEvent.Applicable.Result.DEFAULT, speed.getResult());
            gates.when(WorldAwakenedFeatureGates::ascensionEnabled).thenReturn(false);
            WorldAwakenedAscensionPassives.heal(heal);
            assertEquals(6, heal.getAmount());
        }
    }

    @Test
    void successfulStrikeAppliesOneOnHitEffectAndCapsHealingAtPreHitHealth() {
        grant("life_steal_minor", "{\"amount\":0.5}");
        grant("on_hit_effect_passive", "{\"effect\":\"minecraft:slowness\"}");
        when(player.getExistingDataOrNull(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)).thenReturn(state);
        when(player.getRandom()).thenReturn(RandomSource.create(1));
        when(player.getHealth()).thenReturn(8F);
        when(player.getMaxHealth()).thenReturn(20F);
        when(player.isAlive()).thenReturn(true);
        var target = mock(LivingEntity.class);
        when(target.isAlive()).thenReturn(true);
        when(target.getHealth()).thenReturn(4F);
        var source = mock(DamageSource.class);
        when(source.is(DamageTypeTags.IS_PLAYER_ATTACK)).thenReturn(true);
        when(source.getEntity()).thenReturn(player);
        var container = new DamageContainer(source, 50);
        var hooks = new WorldAwakenedAscensionPassives();
        try (var gates = mockStatic(WorldAwakenedFeatureGates.class)) {
            gates.when(WorldAwakenedFeatureGates::modEnabled).thenReturn(true);
            gates.when(WorldAwakenedFeatureGates::ascensionEnabled).thenReturn(true);
            hooks.pre(new LivingDamageEvent.Pre(target, container));
            hooks.post(new LivingDamageEvent.Post(target, container));
            hooks.post(new LivingDamageEvent.Post(target, container));
            verify(player).heal(2F);
            verify(target).addEffect(any(MobEffectInstance.class), eq(player));
        }
    }

    @Test void journalCombinesCappedPassivesAndDeduplicatesDetection() {
        grant("xp_gain_bonus","{\"amount\":0.1}");
        state.project(player,id("second"),component("worldawakened:xp_gain_bonus","{\"amount\":0.2}"));
        grant("elite_detection","{}");
        state.project(player,id("third"),component("worldawakened:elite_detection","{}"));
        grant("fall_damage_reduction","{\"amount\":0.75}");
        state.project(player,id("fourth"),component("worldawakened:fall_damage_reduction","{\"amount\":0.5}"));
        var entries = state.displayBonuses();
        assertEquals(3,entries.size());
        assertEquals(1.0,state.bonus("fall_damage_reduction"));
        assertTrue(entries.get(1).text().toString().contains("+100%"));
        assertTrue(entries.get(2).text().toString().contains("+30%"));
    }

}
