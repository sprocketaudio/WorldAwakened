package net.sprocketgames.worldawakened.network;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
/** A visual strike only. No weather entity is created on the server. */
public record ChargedStrikePayload(double x,double y,double z,long seed) implements CustomPacketPayload {
 public static final Type<ChargedStrikePayload> TYPE=new Type<>(WorldAwakenedConstants.id("charged_strike"));
 public static final StreamCodec<RegistryFriendlyByteBuf,ChargedStrikePayload> CODEC=StreamCodec.of(
  (b,p)->{b.writeDouble(p.x());b.writeDouble(p.y());b.writeDouble(p.z());b.writeLong(p.seed());},
  b->new ChargedStrikePayload(b.readDouble(),b.readDouble(),b.readDouble(),b.readLong()));
 @Override public Type<ChargedStrikePayload> type(){return TYPE;}
}
