package net.sprocketgames.worldawakened.mutator;
import java.util.function.Consumer;
import com.google.gson.*;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.effect.*;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
@Mod("worldawakened")
public class BurstGameChecks {
 public BurstGameChecks(IEventBus bus) {
  var tests=DeferredRegister.<Consumer<GameTestHelper>>create(Registries.TEST_FUNCTION,"worldawakened");
  tests.register("burst",()->BurstGameChecks::verify);tests.register(bus);
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
   (net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable e)->{
    if(e.getEntity().getPersistentData().getBooleanOr("test:resist",false))
     e.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
   });
 }
 static void verify(GameTestHelper h) {
  var world=h.getLevel(); var attacker=EntityType.ZOMBIE.create(world,EntitySpawnReason.COMMAND);
  var p=JsonParser.parseString("""
   {"effect":"minecraft:slowness","duration_ticks":60,"amplifier":1,"chance":1,
    "success_particles":{"particle":"minecraft:snowflake","count":8,"cooldown_ticks":10}}
   """).getAsJsonObject();
  h.assertTrue(WorldAwakenedMutationCombatState.appendOnHitEffect(attacker.getPersistentData(),p).isEmpty(),"could not compile burst");
  var victim=EntityType.COW.create(world,EntitySpawnReason.COMMAND);
  var service=WorldAwakenedMod.MUTATOR_SERVICE;
  h.assertTrue(!service.onMobDamageDealt(attacker,victim,1).appliedEffects().isEmpty(),"accepted effect failed");
  h.assertTrue(victim.getEffect(MobEffects.SLOWNESS).getAmplifier()==1,"wrong slowness amplifier");
  var settings=OnHitBurst.parse(p).orElseThrow();
  h.assertTrue(!OnHitBurst.emit(victim,settings),"success failed to take victim cooldown");
  victim.removeEffect(MobEffects.SLOWNESS);
  victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,1,1),attacker);
  h.assertTrue(!service.onMobDamageDealt(attacker,victim,1).appliedEffects().isEmpty(),"refresh failed");
  var resistant=EntityType.COW.create(world,EntitySpawnReason.COMMAND);
  resistant.getPersistentData().putBoolean("test:resist",true);
  h.assertTrue(service.onMobDamageDealt(attacker,resistant,1).appliedEffects().isEmpty(),"resisted effect applied");
  h.assertTrue(OnHitBurst.emit(resistant,settings),"resisted effect consumed burst cooldown");
  var zero=EntityType.ZOMBIE.create(world,EntitySpawnReason.COMMAND);
  p.addProperty("chance",0);
  WorldAwakenedMutationCombatState.appendOnHitEffect(zero.getPersistentData(),p);
  var untouched=EntityType.COW.create(world,EntitySpawnReason.COMMAND);
  h.assertTrue(service.onMobDamageDealt(zero,untouched,1).appliedEffects().isEmpty(),"failed roll applied effect");
  h.assertTrue(OnHitBurst.emit(untouched,settings),"failed roll consumed burst cooldown");
  System.out.println("WA-BURST accepted slowness, refresh, resistance and failed chance PASS");
  h.succeed();
 }
}
