package net.sprocketgames.worldawakened.compat;

import java.util.LinkedHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
import net.sprocketgames.worldawakened.ascension.AscensionPresentation;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance;

import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/** Discovered only by Jade. No Jade classes are referenced by the common entry point. */
@WailaPlugin
public final class WorldAwakenedJadePlugin implements IWailaPlugin {
    private static final Identifier ID = WorldAwakenedConstants.id("mutation");
    private static final String KEY = "worldawakened:mutation";

    @Override public void register(IWailaCommonRegistration registration) {
        registration.registerEntityDataProvider(Data.INSTANCE, Mob.class);
    }

    @Override public void registerClient(IWailaClientRegistration registration) {
        registration.registerEntityComponent(Tooltip.INSTANCE, Mob.class);
    }

    private enum Data implements IServerDataProvider<EntityAccessor> {
        INSTANCE;
        @Override public Identifier getUid() { return ID; }

        @Override public void appendServerData(CompoundTag output, EntityAccessor accessor) {
            if (!WorldAwakenedFeatureGates.mutatorsEnabled() || !WorldAwakenedFeatureGates.modEnabled()) return;
            var entity = accessor.getEntity();
            var tag = entity.getPersistentData();
            if (!tag.contains(WorldAwakenedMutationProvenance.WA_MUTATION_IDS)) return;
            // Read only the compact lists. Never decode the component JSON or send full entity data.
            var snapshot = WorldAwakenedMod.DATAPACK_SERVICE.currentSnapshot().data();
            CompoundTag view = new CompoundTag();
            var rarity = Identifier.tryParse(tag.getStringOr(WorldAwakenedMutationProvenance.WA_MUTATION_RARITY,""));
            var definition = rarity == null ? null : snapshot.rarities().get(rarity);
            if (definition != null) {
                view.putString("rarity", AscensionPresentation.component(definition.displayName(), rarity.getPath()).getString());
            }
            String generated = tag.getStringOr(WorldAwakenedMutationProvenance.WA_MUTATION_GENERATED_NAME, "");
            var labels = new LinkedHashSet<String>();
            for (var raw : tag.getListOrEmpty(WorldAwakenedMutationProvenance.WA_MUTATION_IDS)) {
                Identifier id = Identifier.tryParse(raw.asString().orElse(""));
                var mutator = id == null ? null : snapshot.mobMutators().get(id);
                if (mutator != null) labels.add(AscensionPresentation.component(mutator.displayName(), id.getPath()).getString());
                if (labels.size() >= 3) break;
            }
            String title = generated.isBlank() ? String.join(" + ", labels) : generated;
            view.putString("name", title.substring(0,Math.min(64,title.length())));
            var abilities = new LinkedHashSet<String>();
            for (var raw : tag.getListOrEmpty(WorldAwakenedMutationProvenance.WA_MUTATION_COMPONENTS)) {
                Identifier type = Identifier.tryParse(raw.asString().orElse(""));
                if (type == null) continue;
                switch (type.getPath()) {
                    case "glow_style", "ambient_particles", "effect_particles", "name_prefix", "name_suffix" -> {}
                    default -> abilities.add(type.getPath());
                }
                if (abilities.size() >= 6) break;
            }
            view.putString("abilities",String.join(",",abilities));
            output.put(KEY, view);
        }
    }

    private enum Tooltip implements IEntityComponentProvider {
        INSTANCE;
        @Override public Identifier getUid() { return ID; }

        @Override public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            if (!WorldAwakenedClientConfig.SHOW_AFFIX_NAMES.get()) return;
            var data = accessor.getServerData().getCompound(KEY).orElse(null);
            if (data == null) return;
            String name = data.getStringOr("name","");
            String rarity = data.getStringOr("rarity","");
            String visibleName = accessor.getEntity().getName().getString();
            var summary = rarity.isBlank() ? Component.translatable("worldawakened.jade.mutated") : Component.literal(rarity);
            if (!name.isBlank() && !visibleName.contains(name)) summary.append(" · " + name);
            tooltip.add(summary.withStyle(ChatFormatting.GOLD));
            int count = 0;
            for (String ability : data.getStringOr("abilities","").split(",")) {
                if (ability.isBlank() || (!accessor.showDetails() && count++ >= 2)) break;
                tooltip.add(Component.translatableWithFallback("worldawakened.jade." + ability,
                        ability.replace('_',' ')).withStyle(ChatFormatting.AQUA));
            }
        }
    }
}
