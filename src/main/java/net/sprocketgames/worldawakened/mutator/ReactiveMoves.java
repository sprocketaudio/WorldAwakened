package net.sprocketgames.worldawakened.mutator;

import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sprocketgames.worldawakened.network.FlaringEdgePayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ClipContext;

/** Server timers own both warning particles and damage windows. */
public final class ReactiveMoves {
    private static final String ROOT = "worldawakened:reactive_moves";
    private static final Map<Mob, Attack> ATTACKS = new WeakHashMap<>();
    private static final Map<ServerLevel, List<Pause>> PAUSES = new WeakHashMap<>();
    private record Pause(Vec3 position, long until, boolean charged) {}
    private static final class Attack {
        Vec3 point, direction;
        int ticks, travelled;
        boolean launched;
        String type;
        final Set<java.util.UUID> hit=new HashSet<>();
        double radius;
        Attack(Vec3 p, Vec3 d) { point=p; direction=d; }
    }
    private ReactiveMoves() {}
    public static boolean handles(String type) {
        return Set.of("charged_strike","flaring_ring","barbed_guard","replication").contains(type);
    }
    public static Optional<String> validate(String type, JsonObject p) {
        Set<String> keys = type.equals("replication") ? Set.of("warning_threshold","copy_count","size","health_fraction","mutation_chance") : type.equals("barbed_guard") ? Set.of("damage","duration_ticks","cooldown_ticks") :
                type.equals("charged_strike") ? Set.of("range","warning_ticks","radius","damage","cooldown_ticks","shared_pause_ticks") :
                Set.of("warning_ticks","expansion_speed","radius","thickness","damage","cooldown_ticks","shared_pause_ticks");
        for (var key : p.keySet()) {
            if (!keys.contains(key) || !p.get(key).isJsonPrimitive() || !p.getAsJsonPrimitive(key).isNumber())
                return Optional.of("Unknown or nonnumeric move parameter " + key);
            double v=p.get(key).getAsDouble();
            double max=key.equals("range")?48:key.equals("radius")?5:key.equals("speed")?2:key.equals("damage")?100:12000;
            if (!Double.isFinite(v) || v<0 || v==0 && !key.equals("mutation_chance") || v>max || key.endsWith("ticks") && v!=Math.rint(v))
                return Optional.of("Invalid move parameter " + key);
        }
        if(p.has("expansion_speed") && p.get("expansion_speed").getAsDouble()>.25) return Optional.of("expansion_speed must not exceed 0.25 blocks per tick");
        if(p.has("thickness") && (p.get("thickness").getAsDouble()<.1 || p.get("thickness").getAsDouble()>.5)) return Optional.of("thickness must be 0.1 to 0.5");
        for (String fraction : List.of("warning_threshold","size","health_fraction","mutation_chance"))
            if (p.has(fraction) && (p.get(fraction).getAsDouble()>1 || !fraction.equals("mutation_chance") && p.get(fraction).getAsDouble()<=0)) return Optional.of("Invalid fraction " + fraction);
        if (p.has("copy_count") && (p.get("copy_count").getAsDouble()!=Math.rint(p.get("copy_count").getAsDouble()) || p.get("copy_count").getAsInt()<1 || p.get("copy_count").getAsInt()>4)) return Optional.of("copy_count must be 1 to 4");
        if (p.has("warning_ticks") && p.get("warning_ticks").getAsInt()<10)
            return Optional.of("warning_ticks must be at least 10");
        return Optional.empty();
    }
    static void apply(Mob mob,String type,JsonObject p) {
        var root=mob.getPersistentData().getCompoundOrEmpty(ROOT).copy();
        var settings=new CompoundTag();
        for (var e:p.entrySet()) settings.putDouble(e.getKey(),e.getValue().getAsDouble());
        root.put(type,settings);
        mob.getPersistentData().put(ROOT,root);
    }
    static boolean has(Mob mob,String type) { return mob.getPersistentData().getCompoundOrEmpty(ROOT).contains(type); }
    private static double n(CompoundTag p,String key,double fallback) { return p.getDoubleOr(key,fallback); }

    static void melee(ServerLevel level,Mob mob,DamageSource source) {
        if (!has(mob,"barbed_guard") || !mob.isAlive() || !source.isDirect() || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)
                || !(source.getEntity() instanceof LivingEntity hitter) || hitter==mob) return;
        var p=mob.getPersistentData().getCompoundOrEmpty(ROOT).getCompoundOrEmpty("barbed_guard");
        long now=level.getGameTime(), until=p.getLongOr("until",0);
        if(now<until) {
            MobCombatTraits.secondary(()->hitter.hurtServer(level,level.damageSources().thorns(mob),(float)n(p,"damage",3)));
        } else if(now>=p.getLongOr("ready",0)) {
            long end=now+(long)n(p,"duration_ticks",40);
            p.putLong("until",end);
            p.putLong("ready",end+(long)n(p,"cooldown_ticks",100));
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                    SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 0.8F, 1.0F);
        }
    }

    public static boolean replica(net.minecraft.world.entity.Entity entity) { return entity.getPersistentData().getBooleanOr("worldawakened:replica",false); }
    static void tick(ServerLevel level,Mob mob) {
        if(!mob.isAlive()) { ATTACKS.remove(mob); return; }
        var root=mob.getPersistentData().getCompoundOrEmpty(ROOT);
        long now=level.getGameTime();
        if(root.contains("replication") && !replica(mob)) {
            var settings=root.getCompoundOrEmpty("replication");
            if(mob.getHealth()/mob.getMaxHealth()<=n(settings,"warning_threshold",.5) && !settings.getBooleanOr("warned",false)) {
                settings.putBoolean("warned",true);
                level.sendParticles(ParticleTypes.WITCH,mob.getX(),mob.getY()+mob.getBbHeight()*.5,mob.getZ(),18,mob.getBbWidth()*.5,.25,mob.getBbWidth()*.5,.03);
            }
        }
        if(root.contains("barbed_guard")) {
            var guard=root.getCompoundOrEmpty("barbed_guard");
            if(now<guard.getLongOr("until",0)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(mob,
                        new net.sprocketgames.worldawakened.network.GuardOrbitPayload(mob.getId(),now));
            }
        }
        var pending=ATTACKS.get(mob);
        String type=pending!=null?pending.type:root.contains("charged_strike") && now>=root.getCompoundOrEmpty("charged_strike").getLongOr("ready",0)?"charged_strike":root.contains("flaring_ring")?"flaring_ring":null;
        if(type==null) return;
        var p=root.getCompoundOrEmpty(type);
        var target=mob.getTarget();
        if(target==null || !target.isAlive() || target.level()!=level || mob.distanceToSqr(target)>Math.pow(n(p,"range",20),2)) {
            ATTACKS.remove(mob); return;
        }
        var attack=ATTACKS.get(mob);
        boolean charged=type.equals("charged_strike");
        if(attack==null) {
            if(now<p.getLongOr("ready",0) || !mob.hasLineOfSight(target)) return;
            var pauses=PAUSES.computeIfAbsent(level,l->new ArrayList<>());
            pauses.removeIf(v->v.until<=now);
            if(pauses.stream().anyMatch(v->v.charged==charged && v.position.distanceToSqr(mob.position())<1024)) return;
            attack=new Attack(charged?target.position():mob.position(),target.getEyePosition().subtract(mob.getEyePosition()).normalize());
            attack.type=type;
            ATTACKS.put(mob,attack);
            pauses.add(new Pause(mob.position(),now+(long)n(p,"warning_ticks",30)+(long)n(p,"shared_pause_ticks",60)+(charged?0:(long)Math.ceil(n(p,"radius",5)/n(p,"expansion_speed",.15))),charged));
        }
        int warning=(int)n(p,"warning_ticks",30);
        attack.ticks++;
        if(charged) {
            if (attack.ticks == 1) {
                level.playSound(null, attack.point.x, attack.point.y, attack.point.z,
                        SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER, 0.5F, 1.5F);
            }
            double radius=n(p,"radius",2);
            for(int i=0;i<20;i++) {
                double angle=i*Math.PI/10;
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,attack.point.x+Math.cos(angle)*radius,
                        attack.point.y+.1,attack.point.z+Math.sin(angle)*radius,1,0,0,0,0);
            }
            if(attack.ticks>=warning) {
                for(var victim:level.getEntitiesOfClass(LivingEntity.class,new AABB(attack.point,attack.point).inflate(radius,1,radius))) {
                    if(victim==mob || mob.isAlliedTo(victim) || victim.position().subtract(attack.point).horizontalDistanceSqr()>radius*radius
                            || Math.abs(victim.getY()-attack.point.y)>1) continue;
                    if(level.clip(new ClipContext(attack.point.add(0,.2,0),victim.position().add(0,.2,0),
                            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob)).getType()!=HitResult.Type.MISS) continue;
                    victim.hurtServer(level,level.damageSources().mobAttack(mob),(float)n(p,"damage",6));
                }
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(level,null,
                        attack.point.x,attack.point.y,attack.point.z,64,
                        new net.sprocketgames.worldawakened.network.ChargedStrikePayload(attack.point.x,attack.point.y,attack.point.z,level.getRandom().nextLong()));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,attack.point.x,attack.point.y+.5,attack.point.z,24,radius*.3,.5,radius*.3,.1);
                finish(mob,p,now);
            }
        } else {
            mob.getNavigation().stop();
            double maximum=n(p,"radius",5), thickness=n(p,"thickness",.3);
            double old=attack.radius;
            attack.radius = Math.min(maximum, attack.ticks < warning ? 0.55 : Math.max(0.55, old + n(p, "expansion_speed", 0.15)));
            int expansionTick = attack.ticks - warning;
            boolean playExpansionSound = expansionTick >= 0 && expansionTick % 5 == 0
                    && (expansionTick == 0 || attack.radius > old);
            sendFlaringEdge(level, mob, attack, attack.ticks == 1, playExpansionSound);
            if(attack.ticks>=warning) {
                for(var player:level.players()) {
                    if(!player.isAlive() || player.isSpectator() || mob.isAlliedTo(player) || attack.hit.contains(player.getUUID())) continue;
                    Vec3 delta=player.position().subtract(attack.point);
                    double distance=Math.sqrt(delta.horizontalDistanceSqr());
                    if(distance>maximum || distance<old-thickness*.5 || distance>attack.radius+thickness*.5) continue;
                    Vec3 edge=ground(level,mob,attack.point,delta.x,delta.z);
                    if(edge==null || player.getBoundingBox().minY>edge.y+.35 || player.getBoundingBox().maxY<edge.y) continue;
                    attack.hit.add(player.getUUID());
                    player.hurtServer(level,level.damageSources().mobAttack(mob),(float)n(p,"damage",6));
                }
                if(attack.radius>=maximum) finish(mob,p,now);
            }
        }
    }
    private static void sendFlaringEdge(ServerLevel level, Mob source, Attack attack,
            boolean playWarningSound, boolean playExpansionSound) {
        var points = new ArrayList<Vec3>(FlaringEdgePayload.SAMPLE_COUNT);
        for (int i = 0; i < FlaringEdgePayload.SAMPLE_COUNT; i++) {
            double angle = 2 * Math.PI * i / FlaringEdgePayload.SAMPLE_COUNT;
            Vec3 edge = ground(level, source, attack.point, Math.cos(angle) * attack.radius, Math.sin(angle) * attack.radius);
            if (edge != null) points.add(edge);
        }
        if (!points.isEmpty()) {
            PacketDistributor.sendToPlayersNear(level, null, attack.point.x, attack.point.y, attack.point.z,
                    32, new FlaringEdgePayload(points));
            if (playWarningSound) {
                level.playSound(null, attack.point.x, attack.point.y, attack.point.z,
                        SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.5F, 0.8F);
            } else if (playExpansionSound) {
                Vec3 edge = points.getFirst();
                level.playSound(null, edge.x, edge.y, edge.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.5F, 1.0F);
            }
        }
    }

    static Vec3 ground(ServerLevel level,Mob source,Vec3 origin,double dx,double dz) {
        double length=Math.sqrt(dx*dx+dz*dz);
        Vec3 last=origin;
        for(int step=1;step<=Math.max(1,(int)Math.ceil(length/.25));step++) {
            double f=Math.min(1,step*.25/Math.max(.01,length));
            Vec3 column=new Vec3(origin.x+dx*f,last.y+.6,origin.z+dz*f);
            var block=net.minecraft.core.BlockPos.containing(column);
            if(!level.hasChunkAt(block)) return null;
            var trace=level.clip(new ClipContext(column,column.add(0,-1.2,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,source));
            if(trace.getType()!=HitResult.Type.BLOCK || Math.abs(trace.getLocation().y-origin.y)>1) return null;
            Vec3 next=trace.getLocation();
            if(level.clip(new ClipContext(last.add(0,.35,0),next.add(0,.35,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,source)).getType()!=HitResult.Type.MISS) return null;
            last=next;
        }
        return last;
    }

    static void death(ServerLevel level,Mob mob) {
        ATTACKS.remove(mob);
        if (replica(mob) || !has(mob,"replication")) return;
        var p=mob.getPersistentData().getCompoundOrEmpty(ROOT).getCompoundOrEmpty("replication");
        if(p.getBooleanOr("consumed",false)) return;
        p.putBoolean("consumed",true);
        int copyCount = (int) n(p, "copy_count", 2);
        double mutationChance = n(p, "mutation_chance", -1);
        boolean spawnedCopy = false;
        for (int i = 0; i < copyCount; i++) {
            if (MobSummoning.replica(level, mob, n(p, "size", .55), n(p, "health_fraction", .35), mutationChance)) {
                spawnedCopy = true;
            }
        }
        if (spawnedCopy) {
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                    SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
    }
    private static void finish(Mob mob,CompoundTag p,long now) {
        p.putLong("ready",now+(long)n(p,"cooldown_ticks",100));
        ATTACKS.remove(mob);
    }
}
