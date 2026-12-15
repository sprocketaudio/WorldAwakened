package net.sprocketgames.worldawakened.generation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.minecraft.resources.ResourceLocation;

/** Resolves a generated mutation's descriptor prefix once, from its selected effect snapshot. */
public final class WorldAwakenedGeneratedNameResolver {
    private WorldAwakenedGeneratedNameResolver() {
    }

    public static List<String> resolve(List<DescriptorCandidate> candidates, int maximumDescriptors) {
        if (maximumDescriptors <= 0 || candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<DescriptorCandidate> ordered = candidates.stream()
                .filter(candidate -> candidate.descriptor().isPresent())
                .sorted(Comparator.comparingInt(DescriptorCandidate::power).reversed()
                        .thenComparing(candidate -> candidate.descriptor().get(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(candidate -> candidate.sourceId().toString()))
                .toList();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();
        for (DescriptorCandidate candidate : ordered) {
            String descriptor = candidate.descriptor().get().trim();
            if (descriptor.isEmpty() || !seen.add(descriptor.toLowerCase(Locale.ROOT))) {
                continue;
            }
            result.add(descriptor);
            if (result.size() >= maximumDescriptors) {
                break;
            }
        }
        return List.copyOf(result);
    }

    /** Formats an already-resolved descriptor list for a generated Ascension choice. */
    public static String joinAscensionDescriptors(List<String> descriptors) {
        if (descriptors == null || descriptors.isEmpty()) return "";
        if (descriptors.size() == 1) return descriptors.getFirst();
        if (descriptors.size() == 2) return descriptors.getFirst() + " & " + descriptors.get(1);
        return String.join(", ", descriptors.subList(0, descriptors.size() - 1))
                + " & " + descriptors.getLast();
    }

    public record DescriptorCandidate(ResourceLocation sourceId, int power, Optional<String> descriptor) {
        public DescriptorCandidate {
            descriptor = descriptor == null ? Optional.empty() : descriptor.map(String::trim).filter(value -> !value.isEmpty());
        }
    }
}
