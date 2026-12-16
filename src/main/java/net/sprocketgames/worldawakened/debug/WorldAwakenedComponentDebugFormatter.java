package net.sprocketgames.worldawakened.debug;

import java.util.List;
import java.util.stream.Collectors;

import net.minecraft.resources.Identifier;

public final class WorldAwakenedComponentDebugFormatter {
    private WorldAwakenedComponentDebugFormatter() {
    }

    public static String formatAppliedMutation(Identifier definitionId, List<Identifier> componentTypes) {
        return "Applied Mutation: " + definitionId + System.lineSeparator()
                + "Components: " + formatComponentList(componentTypes);
    }

    public static String formatChosenAscensionReward(Identifier definitionId, List<Identifier> componentTypes) {
        return "Chosen Ascension Reward: " + definitionId + System.lineSeparator()
                + "Components: " + formatComponentList(componentTypes);
    }

    public static String formatComponentList(List<Identifier> componentTypes) {
        if (componentTypes.isEmpty()) {
            return "<none>";
        }
        return componentTypes.stream()
                .map(Identifier::toString)
                .collect(Collectors.joining(", "));
    }
}
