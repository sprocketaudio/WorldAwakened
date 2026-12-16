package net.sprocketgames.worldawakened;

import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class SavedDataTestSupport {
    private SavedDataTestSupport() {
    }

    public static <T extends SavedData> T roundTrip(SavedDataType<T> type, T data) {
        var codec = type.codecFactory().create(null);
        var encoded = codec.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return codec.parse(NbtOps.INSTANCE, encoded).getOrThrow();
    }
}
