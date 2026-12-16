package net.sprocketgames.worldawakened.generation;

import java.util.List;
import java.util.Optional;

import net.minecraft.resources.Identifier;

/** Concrete output: never re-resolve this after the owner has persisted it. */
public record WorldAwakenedGeneratedResult(
        String instanceId,
        WorldAwakenedGenerationMode source,
        List<WorldAwakenedGeneratedEffect> effects,
        int totalPower,
        Optional<Identifier> rarityId,
        List<Identifier> provenance) {
    public WorldAwakenedGeneratedResult { effects = List.copyOf(effects); provenance = List.copyOf(provenance); }
}
