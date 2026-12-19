package net.sprocketgames.worldawakened.network;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
public record GuardOrbitPayload(int entity, long time) implements CustomPacketPayload {
 public static final Type<GuardOrbitPayload> TYPE=new Type<>(WorldAwakenedConstants.id("guard_orbit"));
 public static final StreamCodec<RegistryFriendlyByteBuf,GuardOrbitPayload> CODEC=StreamCodec.composite(
  ByteBufCodecs.VAR_INT,GuardOrbitPayload::entity,ByteBufCodecs.VAR_LONG,GuardOrbitPayload::time,GuardOrbitPayload::new);
 @Override public Type<GuardOrbitPayload> type(){return TYPE;}
}
