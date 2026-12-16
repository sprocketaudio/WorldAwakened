package net.sprocketgames.worldawakened.ascension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.Identifier;

/** Shared syntax for pack and editor references. Asset availability is a client concern. */
public final class AscensionThemeId {
    public static final String DEFAULT = "worldawakened:default";
    public static final int MAX_LENGTH = 256;
    public static final Codec<Identifier> CODEC = Codec.STRING.comapFlatMap(
            value -> valid(value) ? DataResult.success(Identifier.parse(value))
                    : DataResult.error(() -> "Expected a namespaced Ascension theme ID such as " + DEFAULT),
            Identifier::toString);

    private AscensionThemeId() {
    }

    public static boolean valid(String value) {
        if (value == null || value.length() > MAX_LENGTH || value.indexOf(':') <= 0) return false;
        Identifier id = Identifier.tryParse(value);
        if (id == null || id.getNamespace().equals(".") || id.getNamespace().equals("..")) return false;
        for (String segment : id.getPath().split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return false;
        }
        return true;
    }
}
