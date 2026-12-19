package net.sprocketgames.worldawakened.mutator;
import com.google.gson.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.util.RandomSource;
import net.minecraft.core.particles.ParticleOptions;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class OnHitBurstTest {
 static JsonObject config(double chance) {
  var p=JsonParser.parseString("""
   {"effect":"minecraft:slowness","duration_ticks":60,"amplifier":1,
    "success_particles":{"particle":"minecraft:snowflake","count":8,"cooldown_ticks":10}}
   """).getAsJsonObject();p.addProperty("chance",chance);return p;
 }
 static Mob attacker(JsonObject p) {
  var mob=mock(Mob.class);var tag=new CompoundTag();
  assertTrue(WorldAwakenedMutationCombatState.appendOnHitEffect(tag,p).isEmpty());
  when(mob.getPersistentData()).thenReturn(tag);when(mob.isAlive()).thenReturn(true);
  return mob;
 }
 static WorldAwakenedMutatorService service() {
  return new WorldAwakenedMutatorService(mock(WorldAwakenedDatapackService.class),mock(WorldAwakenedStageService.class));
 }
 @Test void acceptedRefreshesShareVictimCooldownAcrossAttackers() {
  var world=mock(ServerLevel.class);var victim=mock(LivingEntity.class);
  when(victim.level()).thenReturn(world);when(world.getGameTime()).thenReturn(100L);
  when(victim.addEffect(any(MobEffectInstance.class),any(Entity.class))).thenReturn(true);
  var first=attacker(config(1));var second=attacker(config(1));var service=service();
  service.onMobDamageDealt(first,victim,1);
  service.onMobDamageDealt(second,victim,1);
  verify(world,times(1)).sendParticles(any(ParticleOptions.class),anyDouble(),anyDouble(),anyDouble(),eq(8),anyDouble(),anyDouble(),anyDouble(),anyDouble());
  when(world.getGameTime()).thenReturn(110L);
  service.onMobDamageDealt(second,victim,1);
  verify(world,times(2)).sendParticles(any(ParticleOptions.class),anyDouble(),anyDouble(),anyDouble(),eq(8),anyDouble(),anyDouble(),anyDouble(),anyDouble());
 }
 @Test void rejectedEffectAndFailedRollCannotEmit() {
  var world=mock(ServerLevel.class);var victim=mock(LivingEntity.class);
  when(victim.level()).thenReturn(world);
  when(victim.addEffect(any(MobEffectInstance.class),any(Entity.class))).thenReturn(false);
  service().onMobDamageDealt(attacker(config(1)),victim,1);
  verifyNoInteractions(world);
  var zero=attacker(config(0));var random=mock(RandomSource.class);
  when(zero.getRandom()).thenReturn(random);when(random.nextDouble()).thenReturn(.5);
  clearInvocations(victim);
  service().onMobDamageDealt(zero,victim,1);
  verify(victim,never()).addEffect(any(MobEffectInstance.class),any(Entity.class));
  verifyNoInteractions(world);
 }
 @Test void authoredSlownessReplacesFrostPackageApplication() {
  var world=mock(ServerLevel.class);var victim=mock(LivingEntity.class);var attacker=attacker(config(1));
  when(victim.isAlive()).thenReturn(true);when(victim.level()).thenReturn(world);
  when(victim.addEffect(any(MobEffectInstance.class),any(Entity.class))).thenReturn(true);
  MobCombatTraits.compile("frost_package",new JsonObject()).onHit(world,attacker,victim);
  verify(victim,never()).addEffect(any(MobEffectInstance.class),any(Entity.class));
  service().onMobDamageDealt(attacker,victim,1);
  verify(victim,times(1)).addEffect(any(MobEffectInstance.class),eq(attacker));
 }
 @Test void persistenceAndDustOptionsSurviveReload() {
  var p=config(1);var burst=p.getAsJsonObject("success_particles");
  burst.addProperty("particle","minecraft:dust");burst.addProperty("color","#aa44ff");burst.addProperty("size",1.2);
  var tag=new CompoundTag();assertTrue(WorldAwakenedMutationCombatState.appendOnHitEffect(tag,p).isEmpty());
  var loaded=WorldAwakenedMutationCombatState.onHitEffects(tag.copy()).getFirst().burst().orElseThrow();
  assertEquals(10,loaded.cooldownTicks());assertTrue(loaded.emitter().resolveParticleOptions().isPresent());
  assertEquals(0xaa44ff,loaded.emitter().colorOverrideRgb().orElseThrow());
  burst.addProperty("count",1000);assertTrue(WorldAwakenedMutationCombatState.parseOnHitEffect(p).isEmpty());
 }
}
