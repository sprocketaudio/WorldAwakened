package net.sprocketgames.worldawakened.util;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import net.neoforged.fml.ModList;

/** The loader's mod list is fixed for this JVM. Data reloads change definitions, never this index. */
public final class LoadedMods {
    private LoadedMods() {}

    public static final Set<String> IDS = ModList.get().getMods().stream()
            .map(mod -> mod.getModId().toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());
}
