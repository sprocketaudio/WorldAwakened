package net.sprocketgames.worldawakened.ascension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.sprocketgames.worldawakened.data.definition.AscensionComponentDefinition;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationCombatState;
import net.sprocketgames.worldawakened.network.JourneyPayload.Bonus;

/**
 * Server-only projection of chosen and unsuppressed passives. Replaced at reconciliation.
 * Event processing never reads a datapack or walks the player's saved choices.
 */
public final class AscensionPassiveState {
    static final double DEFAULT_DAMAGE_RESISTANCE = 0.25;
    record Hit(Holder<MobEffect> effect, int duration, int amplifier, double chance) {}

    final Map<Identifier,AscensionAttribute> attributes = new HashMap<>();
    private final Set<Identifier> sources = new HashSet<>();
    private final Map<String, Double> bonuses = new HashMap<>();
    private final Map<ResourceKey<DamageType>, Double> resistance = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private double fractionalXp;

    /** The component's registry validator has already run. */
    Optional<String> project(ServerPlayer player, Identifier source, AscensionComponentDefinition component) {
        if (sources.contains(source)) return Optional.empty();
        var params = component.parameters();
        String path = component.type().getPath();
        double amount = params.has("amount") ? params.get("amount").getAsDouble() : 1.0;
        switch (path) {
            case "damage_type_resistance" -> {
                amount = params.has("amount") ? amount : DEFAULT_DAMAGE_RESISTANCE;
                String target = params.get("damage_type").getAsString();
                if (!resolveResistance(player.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE), target, amount)) {
                    return Optional.of("unknown or empty damage type or tag " + target);
                }
            }
            case "on_hit_effect_passive" -> {
                var effect = WorldAwakenedMutationCombatState.parseOnHitEffect(params).orElseThrow();
                var holder = BuiltInRegistries.MOB_EFFECT.get(effect.effectId());
                if (holder.isEmpty()) return Optional.of("unavailable effect " + effect.effectId());
                if (hits.size() >= WorldAwakenedMutationCombatState.MAX_ON_HIT_EFFECTS) {
                    return Optional.of("on-hit effect budget exhausted");
                }
                hits.add(new Hit(holder.get(), effect.durationTicks(), effect.amplifier(), effect.chance()));
            }
            default -> { }
        }
        sources.add(source);
        bonuses.merge(path, amount, Double::sum);
        return Optional.empty();
    }

    private boolean resolveResistance(Registry<DamageType> registry, String target, double amount) {
        if (target.startsWith("#")) {
            var members = registry.get(TagKey.create(Registries.DAMAGE_TYPE, Identifier.parse(target.substring(1))));
            if (members.isEmpty() || members.get().size() == 0) return false;
            for (var holder : members.get()) {
                holder.unwrapKey().ifPresent(key -> resistance.merge(key, amount, Double::sum));
            }
        } else {
            var key = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.parse(target));
            if (registry.get(key).isEmpty()) return false;
            resistance.merge(key, amount, Double::sum);
        }
        return true;
    }

    double resistance(Holder<DamageType> type) {
        if (resistance.isEmpty()) return 0;
        return Math.min(1, resistance.getOrDefault(type.unwrapKey().orElse(null), 0.0));
    }

    double bonus(String path) {
        double cap = switch (path) {
            case "xp_gain_bonus", "healing_efficiency_bonus" -> 10;
            case "extra_revival_buffer" -> 20;
            default -> 1;
        };
        return Math.min(cap, bonuses.getOrDefault(path, 0.0));
    }

    List<Hit> hits() {
        return hits;
    }

    List<Bonus> displayBonuses() {
        List<Bonus> result = new ArrayList<>();
        for (String key : new java.util.TreeSet<>(bonuses.keySet())) {
            if (key.equals("damage_type_resistance") || key.equals("on_hit_effect_passive")) continue;
            Component hint = Component.translatableWithFallback("worldawakened.journal.hint."+key,"");
            Component text = switch (key) {
                case "fire_resistance_passive","night_vision_passive","hostile_wall_sense","elite_detection","loot_detection"
                        -> Component.translatable("worldawakened.ascension.effect."+key);
                default -> AscensionPresentation.amount(key,bonus(key)).text();
            };
            result.add(new Bonus(text,hint));
        }
        resistance.entrySet().stream().sorted(java.util.Comparator.comparing(e->e.getKey().identifier().toString()))
                .forEach(e -> {
                    var id=e.getKey().identifier();
                    var name=Component.translatableWithFallback(id.toLanguageKey("damage_type"),
                            AscensionPresentation.readable(id.getPath()));
                    result.add(new Bonus(Component.translatable("worldawakened.journal.resistance",
                            percent(Math.min(1,e.getValue())),name),Component.empty()));
                });
        for (var hit : hits) {
            var text=Component.translatable("worldawakened.journal.on_hit",hit.effect().value().getDisplayName(),
                    percent(hit.chance()));
            var hint = hit.effect().value().isInstantenous()
                    ? Component.translatable("worldawakened.journal.instant_hit",percent(hit.chance()),hit.amplifier()+1)
                    : Component.translatable("worldawakened.journal.hit_details",percent(hit.chance()),
                            hit.amplifier()+1,hit.duration()/20.0);
            result.add(new Bonus(text,hint));
        }
        return result;
    }

    private static String percent(double value) {
        return java.math.BigDecimal.valueOf(value).movePointRight(2)
                .setScale(8,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+"%";
    }

    int boostedXp(int base) {
        double ratio = bonus("xp_gain_bonus");
        if (base <= 0 || ratio == 0) return base;
        double extra = base * ratio + fractionalXp;
        double whole = Math.floor(extra + 1.0e-9);
        fractionalXp = Math.max(0, extra - whole);
        return (int)Math.min(Integer.MAX_VALUE, base + whole);
    }
}
