package net.sprocketgames.worldawakened.carrier;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public final class WorldAwakenedOwnedCarrierState {
    private static final StreamCodec<RegistryFriendlyByteBuf, LinkedHashMap<Identifier, Identifier>> MAP_STREAM_CODEC = StreamCodec.of(
            (buffer, map) -> {
                buffer.writeVarInt(map.size());
                map.forEach((stableKey, carrierId) -> {
                    Identifier.STREAM_CODEC.encode(buffer, stableKey);
                    Identifier.STREAM_CODEC.encode(buffer, carrierId);
                });
            },
            buffer -> {
                int size = buffer.readVarInt();
                LinkedHashMap<Identifier, Identifier> map = new LinkedHashMap<>();
                for (int index = 0; index < size; index++) {
                    Identifier stableKey = Identifier.STREAM_CODEC.decode(buffer);
                    Identifier carrierId = Identifier.STREAM_CODEC.decode(buffer);
                    map.put(stableKey, carrierId);
                }
                return map;
            });

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldAwakenedOwnedCarrierState> STREAM_CODEC = StreamCodec.composite(
            MAP_STREAM_CODEC,
            WorldAwakenedOwnedCarrierState::mutableSnapshot,
            WorldAwakenedOwnedCarrierState::fromMap);

    private final Map<Identifier, Identifier> carriersByStableKey = new LinkedHashMap<>();

    public static WorldAwakenedOwnedCarrierState fromMap(Map<Identifier, Identifier> carriersByStableKey) {
        WorldAwakenedOwnedCarrierState state = new WorldAwakenedOwnedCarrierState();
        state.carriersByStableKey.putAll(carriersByStableKey);
        return state;
    }

    public boolean clear() {
        if (carriersByStableKey.isEmpty()) {
            return false;
        }
        carriersByStableKey.clear();
        return true;
    }

    public boolean put(Identifier stableKey, Identifier carrierId) {
        Identifier previous = carriersByStableKey.put(stableKey, carrierId);
        return !carrierId.equals(previous);
    }

    public boolean hasCarrier(Identifier carrierId) {
        return carriersByStableKey.containsValue(carrierId);
    }

    public Map<Identifier, Identifier> snapshot() {
        return Map.copyOf(carriersByStableKey);
    }

    LinkedHashMap<Identifier, Identifier> mutableSnapshot() {
        return new LinkedHashMap<>(carriersByStableKey);
    }
}
