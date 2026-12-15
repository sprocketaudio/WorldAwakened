package net.sprocketgames.worldawakened.generation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class WorldAwakenedGeneratedNameResolverTest {
    @Test
    void resolvesOneTwoThreeAndFiveDescriptorsWithinConfiguredLimit() {
        List<WorldAwakenedGeneratedNameResolver.DescriptorCandidate> candidates = List.of(
                candidate("swift", 1, "Swift"), candidate("hulking", 5, "Hulking"),
                candidate("vampiric", 4, "Vampiric"), candidate("stormcaller", 3, "Stormcaller"),
                candidate("armoured", 2, "Armoured"));

        assertEquals(List.of("Hulking"), WorldAwakenedGeneratedNameResolver.resolve(candidates, 1));
        assertEquals(List.of("Hulking", "Vampiric"), WorldAwakenedGeneratedNameResolver.resolve(candidates, 2));
        assertEquals(List.of("Hulking", "Vampiric", "Stormcaller"), WorldAwakenedGeneratedNameResolver.resolve(candidates, 3));
        assertEquals(List.of("Hulking", "Vampiric", "Stormcaller", "Armoured", "Swift"),
                WorldAwakenedGeneratedNameResolver.resolve(candidates, 5));
        assertEquals(List.of(), WorldAwakenedGeneratedNameResolver.resolve(candidates, 0));
    }

    @Test
    void ignoresMissingAndDuplicateDescriptorsAndBreaksPowerTiesDeterministically() {
        List<WorldAwakenedGeneratedNameResolver.DescriptorCandidate> candidates = List.of(
                candidate("zulu", 4, "Swift"), candidate("alpha", 4, "Armoured"),
                candidate("duplicate", 9, "swift"), candidate("missing", 99, null));

        assertEquals(List.of("swift", "Armoured"), WorldAwakenedGeneratedNameResolver.resolve(candidates, 5));
    }

    private static WorldAwakenedGeneratedNameResolver.DescriptorCandidate candidate(String id, int power, String descriptor) {
        return new WorldAwakenedGeneratedNameResolver.DescriptorCandidate(
                ResourceLocation.fromNamespaceAndPath("test", id), power, Optional.ofNullable(descriptor));
    }
}
