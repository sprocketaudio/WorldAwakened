package net.sprocketgames.worldawakened.client.render;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.sprocketgames.worldawakened.network.ChargedStrikePayload;

/** Vanilla bolt geometry, with no vanilla lightning tick or world interactions. */
public final class ChargedStrikeVisual {
 private static final AtomicInteger IDS=new AtomicInteger(-2000000);
 private ChargedStrikeVisual(){}
 public static void show(ChargedStrikePayload strike) {
  var level=Minecraft.getInstance().level;
  if(level==null || !Double.isFinite(strike.x()) || !Double.isFinite(strike.y()) || !Double.isFinite(strike.z()))return;
  var bolt=new LightningBolt(EntityType.LIGHTNING_BOLT,level) {
   @Override public void tick() {
    if(++tickCount>=6) discard();
   }
  };
  bolt.setId(IDS.decrementAndGet());
  bolt.seed=strike.seed();
  bolt.setVisualOnly(true);
  bolt.setPos(strike.x(),strike.y(),strike.z());
  level.addEntity(bolt);
  var random = bolt.getRandom();
  level.playLocalSound(strike.x(), strike.y(), strike.z(), SoundEvents.LIGHTNING_BOLT_THUNDER,
      SoundSource.WEATHER, 10000.0F, 0.8F + random.nextFloat() * 0.2F, false);
  level.playLocalSound(strike.x(), strike.y(), strike.z(), SoundEvents.LIGHTNING_BOLT_IMPACT,
      SoundSource.WEATHER, 2.0F, 0.5F + random.nextFloat() * 0.2F, false);
 }
}
