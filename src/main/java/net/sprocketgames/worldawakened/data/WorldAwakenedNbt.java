package net.sprocketgames.worldawakened.data;

import java.util.Optional;

import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

public final class WorldAwakenedNbt {
    private WorldAwakenedNbt() {
    }

    // Lists may mix tag types. Never pass a missing or blank value to Minecraft as a default path.
    public static Optional<Identifier> readIdentifier(Tag tag) {
        if (!(tag instanceof StringTag text) || text.value().isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(Identifier.tryParse(text.value()));
    }
}
