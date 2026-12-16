package net.sprocketgames.worldawakened;

import java.util.List;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;

/** NeoForge's JUnit bootstrap loads mods but does not run the world reload that binds item components. */
public final class VanillaItemTestSupport {
    private static final RegistryAccess.Frozen REGISTRIES = loadRegistries();

    private VanillaItemTestSupport() {
    }

    public static RegistryAccess.Frozen registries() {
        return REGISTRIES;
    }

    private static RegistryAccess.Frozen loadRegistries() {
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(ServerPacksSource.createVanillaPackSource()))) {
            var layers = RegistryLayer.createRegistryAccess();
            var builtIns = layers.getLayer(RegistryLayer.STATIC);
            var tags = TagLoader.loadTagsForExistingRegistries(resources, builtIns);
            var worldgen = RegistryDataLoader.load(resources, TagLoader.buildUpdatedLookups(builtIns, tags),
                    RegistryDataLoader.WORLDGEN_REGISTRIES, Runnable::run, tags).join();
            var registries = layers.replaceFrom(RegistryLayer.WORLDGEN, worldgen).compositeAccess();
            tags.forEach(tag -> tag.apply());
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(pending -> pending.apply());
            return registries;
        }
    }
}
