package net.sprocketgames.worldawakened.data.load;

import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDiagnosticCodes;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.config.WorldAwakenedProfileOverrideService;

public final class WorldAwakenedDatapackService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final AtomicReference<WorldAwakenedDatapackSnapshot> snapshot = new AtomicReference<>(WorldAwakenedDatapackSnapshot.empty());
    private final AtomicReference<WorldAwakenedDatapackSnapshot> sourceSnapshot = new AtomicReference<>(WorldAwakenedDatapackSnapshot.empty());
    private final AtomicLong generationCounter = new AtomicLong(0L);

    private final java.util.List<Runnable> reloadCompilers = new java.util.ArrayList<>();

    /** Registered once during mod setup. Build the runtime indexes on publication, before the next event. */
    public void onPublish(Runnable compiler) {
        reloadCompilers.add(compiler);
    }

    public WorldAwakenedDatapackSnapshot currentSnapshot() {
        return snapshot.get();
    }

    public WorldAwakenedDatapackSnapshot sourceSnapshot() {
        return sourceSnapshot.get();
    }

    public WorldAwakenedDatapackSnapshot compile(ResourceManager resourceManager, net.neoforged.neoforge.common.conditions.ICondition.IContext registries) {
        return WorldAwakenedDatapackLoader.load(resourceManager, registries, LOGGER);
    }

    public WorldAwakenedDatapackSnapshot compile(MinecraftServer server) {
        var context = new net.neoforged.neoforge.common.conditions.ConditionContext(
                java.util.List.of(), server.registryAccess(), server.getWorldData().enabledFeatures());
        return compile(server.getResourceManager(), context);
    }

    public void publish(WorldAwakenedDatapackSnapshot next, String source) {
        sourceSnapshot.set(next);
        next = WorldAwakenedProfileOverrideService.overlay(next);
        WorldAwakenedDatapackSnapshot previous = snapshot.get();
        long generation = generationCounter.incrementAndGet();
        WorldAwakenedDatapackSnapshot published = next.withGeneration(generation);
        snapshot.set(published);
        for (Runnable compiler : reloadCompilers) compiler.run();
        WorldAwakenedLog.info(
                LOGGER,
                WorldAwakenedLogCategory.DATA_LOAD,
                "Published datapack snapshot from {} at {} generation={} previous_generation={}",
                source,
                published.loadedAt(),
                published.generation(),
                previous.generation());
    }

    public WorldAwakenedDatapackSnapshot pinSnapshot(WorldAwakenedDatapackSnapshot pinned, String context) {
        WorldAwakenedDatapackSnapshot live = snapshot.get();
        if (live.generation() != pinned.generation()) {
            WorldAwakenedLog.warn(
                    LOGGER,
                    WorldAwakenedLogCategory.DATA_LOAD,
                    "Blocked mixed compiled graph state: code={} context={} pinned_generation={} pinned_loaded_at={} live_generation={} live_loaded_at={}",
                    WorldAwakenedDiagnosticCodes.COMPILED_GRAPH_MIXED_STATE_BLOCKED,
                    context,
                    pinned.generation(),
                    pinned.loadedAt(),
                    live.generation(),
                    live.loadedAt());
        }
        return pinned;
    }

    public WorldAwakenedDatapackSnapshot reloadFromServer(MinecraftServer server, String source) {
        WorldAwakenedDatapackSnapshot next = compile(server);
        publish(next, source);
        return next;
    }
}
