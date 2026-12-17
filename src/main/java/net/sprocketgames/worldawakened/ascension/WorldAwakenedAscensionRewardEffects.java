package net.sprocketgames.worldawakened.ascension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentRegistry;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierService;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDiagnosticCodes;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.data.definition.AscensionComponentDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.network.JourneyPayload.Bonus;

public final class WorldAwakenedAscensionRewardEffects {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<Holder<Attribute>> MANAGED_ATTRIBUTES = Set.of(
            Attributes.MAX_HEALTH,
            Attributes.ARMOR,
            Attributes.ARMOR_TOUGHNESS,
            Attributes.ATTACK_DAMAGE,
            Attributes.MOVEMENT_SPEED,
            Attributes.KNOCKBACK_RESISTANCE,
            Attributes.LUCK,
            Attributes.STEP_HEIGHT,
            Attributes.JUMP_STRENGTH,
            Attributes.WATER_MOVEMENT_EFFICIENCY,
            Attributes.ENTITY_INTERACTION_RANGE);

    void clear(ServerPlayer player) {
        WorldAwakenedOwnedCarrierService.clearOwnedCarriers(player);
        var managed = managedAttributes(player);
        if (player.hasData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS)) {
            player.removeData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS);
        }
        for (Holder<Attribute> attribute : managed) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            List<AttributeModifier> existing = new ArrayList<>(instance.getModifiers());
            for (AttributeModifier modifier : existing) {
                Identifier modifierId = modifier.id();
                if (isWorldAwakenedOwnedModifier(modifierId)) {
                    instance.removeModifier(modifier);
                }
            }
        }
    }

    void apply(ServerPlayer player, AscensionRewardDefinition reward, Set<String> suppressedComponentKeys) {
        Set<String> suppressed = suppressedComponentKeys == null ? Set.of() : new LinkedHashSet<>(suppressedComponentKeys);
        for (int index = 0; index < reward.components().size(); index++) {
            AscensionComponentDefinition component = reward.components().get(index);
            if (!component.enabled()) {
                continue;
            }
            if (suppressed.contains(WorldAwakenedAscensionComponentKeys.componentKey(index, component))) {
                continue;
            }
            if (!hasLiveRuntimeHandler(component.type())) {
                logComponentFailure(player, reward.id(), component.type(),
                        WorldAwakenedDiagnosticCodes.REWARD_COMPONENT_SKIPPED_UNAVAILABLE_SURFACE,
                        "no safe WA-owned runtime surface is implemented for this component type");
                continue;
            }
            // Frozen choices can outlive registry entries and datapack validation.
            Optional<String> error = WorldAwakenedAscensionComponentRegistry.lookup(component.type())
                    .orElseThrow().parameterValidator().validate(component.parameters());
            if (error.isPresent()) {
                logComponentFailure(player, reward.id(), component.type(),
                        WorldAwakenedDiagnosticCodes.ASCENSION_RECONCILE_COMPONENT_PARAM_INVALID, error.get());
                continue;
            }
            var attribute = attributeFor(component);
            if (attribute.isPresent()) {
                applyModifier(player, attribute.get(), component, reward.id(), index);
                continue;
            }
            var key = stableOwnedKey(reward.id(), index);
            var state = player.getData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS);
            var failure = state.project(player, key, component);
            if (failure.isPresent()) {
                logComponentFailure(player, reward.id(), component.type(),
                        WorldAwakenedDiagnosticCodes.REWARD_COMPONENT_SKIPPED_UNAVAILABLE_SURFACE, failure.get());
                continue;
            }
            WorldAwakenedOwnedCarrierService.applyOwnedCarrier(player, key, component.type());
        }
    }

    /** Return the combined, capped server projection of a passive. Boolean passives yield 1 or 0. */
    public static double bonus(ServerPlayer player, String type) {
        var state = passives(player);
        return state == null ? 0 : state.bonus(type);
    }

    public static List<Bonus> passiveBonuses(ServerPlayer player) {
        var state = passives(player);
        return state == null ? List.of() : state.displayBonuses();
    }

    static AscensionPassiveState passives(ServerPlayer player) {
        if (player == null) return null;
        var state = player.getExistingDataOrNull(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS);
        return state != null && WorldAwakenedFeatureGates.modEnabled()
                && WorldAwakenedFeatureGates.ascensionEnabled() ? state : null;
    }

    private static void applyModifier(
            ServerPlayer player,
            Holder<Attribute> attribute,
            AscensionComponentDefinition component,
            Identifier rewardId,
            int index) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            logComponentFailure(
                    player,
                    rewardId,
                    component.type(),
                    WorldAwakenedDiagnosticCodes.PLAYER_ATTRIBUTE_SURFACE_MISSING,
                    "attribute " + attribute.unwrapKey().map(key -> key.identifier().toString()).orElse("<unknown>") + " is unavailable");
            return;
        }

        double amount = component.parameters().get("amount").getAsDouble();
        Identifier modifierId = stableOwnedKey(rewardId, index);
        instance.removeModifier(modifierId);
        if (component.type().equals(AscensionAttribute.TYPE)) {
            var spec = AscensionAttribute.read(component.parameters());
            // Claims survive saves. Rebuild transient modifiers and their display metadata together.
            player.getData(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS).attributes.put(modifierId,spec);
            instance.addTransientModifier(new AttributeModifier(modifierId,amount,spec.operation()));
        } else instance.addPermanentModifier(new AttributeModifier(modifierId,amount,AttributeModifier.Operation.ADD_VALUE));
    }

    private static Identifier stableOwnedKey(Identifier rewardId, int index) {
        return Identifier.fromNamespaceAndPath(
                WorldAwakenedConstants.MOD_ID,
                "ascension/" + rewardId.getNamespace() + "/" + rewardId.getPath() + "/" + index);
    }

    public static Optional<Holder<Attribute>> attributeFor(AscensionComponentDefinition component) {
        if (!component.type().equals(AscensionAttribute.TYPE)) return managedAttributeForComponent(component.type());
        return AscensionAttribute.validate(component.parameters()).isPresent() ? Optional.empty()
                : Optional.of(AscensionAttribute.read(component.parameters()).attribute());
    }

    public static Set<Holder<Attribute>> managedAttributes(ServerPlayer player) {
        var state = player.getExistingDataOrNull(WorldAwakenedOwnedCarrierAttachments.PASSIVE_STATS);
        if (state==null || state.attributes.isEmpty()) return MANAGED_ATTRIBUTES;
        var attributes = new LinkedHashSet<>(MANAGED_ATTRIBUTES);
        state.attributes.values().forEach(spec -> attributes.add(spec.attribute()));
        return attributes;
    }

    public static List<Bonus> attributeBonuses(ServerPlayer player) {
        var state = passives(player);
        var totals = new LinkedHashMap<AscensionAttribute,BigDecimal>();
        for (var attribute : managedAttributes(player).stream()
                .sorted(Comparator.comparing(a -> a.value().getDescriptionId())).toList()) {
            var instance = player.getAttribute(attribute);
            if (instance==null) continue;
            for (var modifier : instance.getModifiers()) {
                if (!isWorldAwakenedOwnedModifier(modifier.id())) continue;
                var spec = state==null ? null : state.attributes.get(modifier.id());
                if (spec==null) spec = new AscensionAttribute(attribute,modifier.operation(),
                        attribute.equals(Attributes.KNOCKBACK_RESISTANCE) || attribute.equals(Attributes.WATER_MOVEMENT_EFFICIENCY),"");
                totals.merge(spec,BigDecimal.valueOf(modifier.amount()),spec::combine);
            }
        }
        var result = new ArrayList<Bonus>();
        totals.forEach((spec,total) -> {
            if (total.signum()!=0) result.add(new Bonus(
                    spec.summary(total).text(),Component.empty()));
        });
        return result;
    }

    public static Optional<Holder<Attribute>> managedAttributeForComponent(Identifier componentType) {
        if (!WorldAwakenedConstants.MOD_ID.equals(componentType.getNamespace())) return Optional.empty();
        return switch (componentType.getPath()) {
            case "max_health_bonus" -> Optional.of(Attributes.MAX_HEALTH);
            case "armor_bonus" -> Optional.of(Attributes.ARMOR);
            case "armor_toughness_bonus" -> Optional.of(Attributes.ARMOR_TOUGHNESS);
            case "attack_damage_bonus" -> Optional.of(Attributes.ATTACK_DAMAGE);
            case "movement_speed_bonus" -> Optional.of(Attributes.MOVEMENT_SPEED);
            case "knockback_resistance_bonus" -> Optional.of(Attributes.KNOCKBACK_RESISTANCE);
            case "luck_bonus" -> Optional.of(Attributes.LUCK);
            case "step_height_bonus" -> Optional.of(Attributes.STEP_HEIGHT);
            case "jump_bonus" -> Optional.of(Attributes.JUMP_STRENGTH);
            case "water_mobility_bonus" -> Optional.of(Attributes.WATER_MOVEMENT_EFFICIENCY);
            case "attack_reach_bonus" -> Optional.of(Attributes.ENTITY_INTERACTION_RANGE);
            default -> Optional.empty();
        };
    }

    public static Optional<Identifier> ownedCarrierForComponent(Identifier componentType) {
        if (!WorldAwakenedConstants.MOD_ID.equals(componentType.getNamespace())) return Optional.empty();
        return switch (componentType.getPath()) {
            case "fire_resistance_passive", "night_vision_passive", "fall_damage_reduction",
                    "debuff_resistance", "damage_type_resistance", "healing_efficiency_bonus",
                    "extra_revival_buffer", "sprint_efficiency", "hostile_wall_sense", "loot_detection",
                    "crit_bonus", "on_hit_effect_passive", "life_steal_minor", "xp_gain_bonus",
                    "loot_quality_bonus", "invasion_reward_bonus", "mutation_resistance_bonus",
                    "elite_detection" -> Optional.of(componentType);
            default -> Optional.empty();
        };
    }

    /** Schema registration alone does not imply a supported projection. */
    public static boolean hasLiveRuntimeHandler(Identifier componentType) {
        return componentType != null && (AscensionAttribute.TYPE.equals(componentType) || managedAttributeForComponent(componentType).isPresent()
                || ownedCarrierForComponent(componentType).isPresent());
    }

    public static Identifier stableOwnedKeyForComponent(Identifier rewardId, int index) {
        return stableOwnedKey(rewardId, index);
    }

    public static boolean isWorldAwakenedOwnedModifier(Identifier modifierId) {
        return modifierId.getNamespace().equals(WorldAwakenedConstants.MOD_ID)
                && modifierId.getPath().startsWith("ascension/");
    }

    private static void logComponentFailure(
            ServerPlayer player,
            Identifier rewardId,
            Identifier componentType,
            String code,
            String detail) {
        WorldAwakenedLog.warn(
                LOGGER,
                WorldAwakenedLogCategory.PIPELINE,
                "Skipped ascension component during reconcile: code={} player={} reward={} component={} detail={}",
                code,
                player.getGameProfile().name(),
                rewardId,
                componentType,
                detail);
    }
}
