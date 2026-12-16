package net.sprocketgames.worldawakened.spawning.selector;

import java.util.Set;

import net.minecraft.resources.Identifier;

public interface WorldAwakenedEntityContextView {
    Identifier entityId();

    Set<Identifier> entityTags();

    String mobCategory();
}

