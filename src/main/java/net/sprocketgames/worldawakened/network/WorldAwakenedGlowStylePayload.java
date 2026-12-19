package net.sprocketgames.worldawakened.network;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedGlowStyleState.*;
public record WorldAwakenedGlowStylePayload(int entityId,List<OwnedStyle> styles,int holdTicks,int transitionTicks)
        implements CustomPacketPayload {
 public static final Type<WorldAwakenedGlowStylePayload> TYPE=new Type<>(WorldAwakenedConstants.id("glow_style_state"));
 public static final StreamCodec<RegistryFriendlyByteBuf,WorldAwakenedGlowStylePayload> STREAM_CODEC=StreamCodec.of(
  (b,p)->{
   b.writeInt(p.entityId()); b.writeVarInt(p.styles().size());
   for(var entry:p.styles()) {
    b.writeUtf(entry.source(),512);var s=entry.style();
    b.writeInt(s.colorRgb());b.writeFloat(s.brightness());b.writeBoolean(s.seeThroughWalls());
    b.writeBoolean(s.pulse());b.writeFloat(s.pulseSpeed());b.writeFloat(s.pulseStrength());
   }
   b.writeVarInt(p.holdTicks());b.writeVarInt(p.transitionTicks());
  },
  b->{
   int id=b.readInt(),count=b.readVarInt();
   if(count<0 || count>64) throw new IllegalArgumentException("Invalid glow count");
   var entries=new java.util.ArrayList<OwnedStyle>();
   for(int i=0;i<count;i++) entries.add(new OwnedStyle(b.readUtf(512),
     new GlowStyleDefinition(b.readInt(),b.readFloat(),b.readBoolean(),b.readBoolean(),b.readFloat(),b.readFloat())));
   return new WorldAwakenedGlowStylePayload(id,List.copyOf(entries),Math.clamp(b.readVarInt(),10,200),Math.clamp(b.readVarInt(),2,40));
  });
 @Override public Type<WorldAwakenedGlowStylePayload> type(){return TYPE;}
}
