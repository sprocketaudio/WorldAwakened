package net.sprocketgames.worldawakened.mutator;
import java.util.*;
import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/** Success-only bursts, with one shared visual budget per victim across all attackers. */
public final class OnHitBurst {
 private OnHitBurst(){}
 public record Settings(WorldAwakenedVisualParticleEmitters.EmitterDefinition emitter,int cooldownTicks){}
 private record Gate(ServerLevel level,long until){}
 private static final Map<LivingEntity,Gate> GATES=new WeakHashMap<>();

 public static Optional<Settings> parse(JsonObject component) {
  if(!component.has("success_particles"))return Optional.empty();
  if(!component.get("success_particles").isJsonObject())throw new IllegalArgumentException("success_particles must be an object");
  JsonObject p=component.getAsJsonObject("success_particles").deepCopy();
  int cooldown=10;
  if(p.has("cooldown_ticks")) {
   var value=p.remove("cooldown_ticks");
   if(!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
      || !Double.isFinite(value.getAsDouble()) || value.getAsDouble()!=Math.rint(value.getAsDouble())
      || value.getAsDouble()<5 || value.getAsDouble()>200)
    throw new IllegalArgumentException("success_particles.cooldown_ticks must be 5 to 200");
   cooldown=value.getAsInt();
  }
  if(p.has("interval_ticks"))throw new IllegalArgumentException("Use cooldown_ticks for a success burst");
  for(var entry:p.entrySet()) if(entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()
      && !Double.isFinite(entry.getValue().getAsDouble())) throw new IllegalArgumentException("Particle values must be finite");
  var error=WorldAwakenedVisualParticleEmitters.validateAmbientParticles(p);
  if(error.isPresent())throw new IllegalArgumentException(error.get());
  return Optional.of(new Settings(WorldAwakenedVisualParticleEmitters.parseAmbientParticles(p).orElseThrow(),cooldown));
 }

 static boolean emit(LivingEntity victim,Settings settings) {
  if(!(victim.level() instanceof ServerLevel level))return false;
  long now=level.getGameTime();
  var previous=GATES.get(victim);
  if(previous!=null && previous.level()==level && now<previous.until())return false;
  var emitter=settings.emitter();
  var options=emitter.resolveParticleOptions();
  if(options.isEmpty())return false;
  GATES.put(victim,new Gate(level,now+settings.cooldownTicks()));
  level.sendParticles(options.get(),victim.getX(),victim.getY()+victim.getBbHeight()*.5,victim.getZ(),
      emitter.count(),emitter.offsetX(),emitter.offsetY(),emitter.offsetZ(),emitter.speed());
  return true;
 }
}
