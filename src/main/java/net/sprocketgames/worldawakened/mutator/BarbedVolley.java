package net.sprocketgames.worldawakened.mutator;

import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sprocketgames.worldawakened.network.BarbedVolleyPayload;

/** One server-owned attack with a shared hit ledger for all three spikes. */
public final class BarbedVolley {
    private static final Map<Mob, Flight> FLIGHTS = new WeakHashMap<>();
    private static final Map<ServerLevel, List<Pause>> PAUSES = new WeakHashMap<>();
    private record Pause(Vec3 point, long until) {}
    private static final class Flight {
        final long start;
        final Settings settings;
        final Set<UUID> hit = new HashSet<>();
        Vec3 previous;
        Vec3 muzzleOrigin;
        Vec3[] points, directions;
        boolean released;
        final boolean[] stopped = new boolean[3];
        double travelled;
        Flight(long start, Vec3 point, Settings settings) {
            this.start = start;
            this.previous = point;
            this.settings = settings;
        }
    }

    record Settings(double range, int warning, double spread, double speed, float damage, int cooldown, int pause) {
        static Settings read(CompoundTag tag) {
            return new Settings(tag.getDoubleOr("range", 16), (int) tag.getDoubleOr("warning_ticks", 40),
                    tag.getDoubleOr("spread_degrees", 15), tag.getDoubleOr("projectile_speed", .45),
                    (float) tag.getDoubleOr("damage", 6), (int) tag.getDoubleOr("cooldown_ticks", 100),
                    (int) tag.getDoubleOr("shared_pause_ticks", 40));
        }
    }

    private BarbedVolley() {}

    static Optional<String> validate(JsonObject parameters) {
        for (var entry : parameters.entrySet()) {
            String key = entry.getKey();
            double min = switch (key) {
                case "range" -> 1;
                case "warning_ticks" -> 20;
                case "spread_degrees", "shared_pause_ticks" -> 0;
                case "projectile_speed" -> .05;
                case "damage", "cooldown_ticks" -> 1;
                default -> Double.NaN;
            };
            double max = switch (key) {
                case "range" -> 48;
                case "spread_degrees" -> 60;
                case "projectile_speed" -> 2;
                case "damage" -> 100;
                default -> 12000;
            };
            if (Double.isNaN(min) || !entry.getValue().isJsonPrimitive()
                    || !entry.getValue().getAsJsonPrimitive().isNumber())
                return Optional.of("Unknown or nonnumeric volley parameter " + key);
            double value = entry.getValue().getAsDouble();
            if (!Double.isFinite(value) || value < min || value > max
                    || key.endsWith("ticks") && value != Math.rint(value))
                return Optional.of("Invalid volley parameter " + key + " (expected " + min + " to " + max + ")");
        }
        return Optional.empty();
    }

    /** Aim is sampled once. Every subsequent simulation step uses these exact directions. */
    static Vec3[] directions(Vec3 origin, Vec3 target, double spread) {
        Vec3 centre = target.subtract(origin).normalize();
        if (centre.lengthSqr() < .001) centre = new Vec3(0, 0, 1);
        double angle = Math.toRadians(spread);
        double cosine = Math.cos(angle), sine = Math.sin(angle);
        return new Vec3[] {
                new Vec3(centre.x * cosine - centre.z * sine, centre.y, centre.z * cosine + centre.x * sine),
                centre,
                new Vec3(centre.x * cosine + centre.z * sine, centre.y, centre.z * cosine - centre.x * sine) };
    }

    public static void cancel(Mob mob) {
        if (FLIGHTS.remove(mob) != null && mob.level() instanceof ServerLevel)
            PacketDistributor.sendToPlayersTrackingEntity(mob, new BarbedVolleyPayload(mob.getId(), List.of(), List.of()));
    }

    static void tick(ServerLevel level, Mob mob, CompoundTag parameters) {
        Flight flight = FLIGHTS.get(mob);
        long now = level.getGameTime();
        if (!mob.isAlive() || mob.isRemoved()) { cancel(mob); return; }
        if (flight == null) {
            if (now < parameters.getLongOr("ready", 0)) return;
            LivingEntity target = mob.getTarget();
            Settings settings = Settings.read(parameters);
            if (target == null || !target.isAlive() || target.level() != level
                    || mob.distanceToSqr(target) > settings.range * settings.range || !mob.hasLineOfSight(target)) return;
            List<Pause> pauses = PAUSES.computeIfAbsent(level, ignored -> new ArrayList<>());
            pauses.removeIf(pause -> pause.until <= now);
            if (pauses.stream().anyMatch(pause -> pause.point.distanceToSqr(mob.position()) < 32 * 32)) return;
            flight = new Flight(now, mob.position(), settings);
            FLIGHTS.put(mob, flight);
            // Reserve the warning, flight and configured quiet interval for nearby sources.
            pauses.add(new Pause(mob.position(), now + settings.warning
                    + (long) Math.ceil(settings.range / settings.speed) + settings.pause));
            parameters.putLong("ready", now + settings.warning
                    + (long) Math.ceil(settings.range / settings.speed) + settings.cooldown);
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.BONE_BLOCK_BREAK,
                    SoundSource.HOSTILE, .8F, 1F);
        }
        Settings settings = flight.settings;
        long age = now - flight.start;
        if (age < settings.warning && mob.position().distanceToSqr(flight.previous) > 4) {
            cancel(mob);
            return;
        }
        flight.previous = mob.position();
        if (age < settings.warning) {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive() || target.level() != level) { cancel(mob); return; }
            mob.getNavigation().stop();
            if (age < settings.warning / 2) {
                Vec3[] points = new Vec3[3];
                Vec3[] facing = new Vec3[3];
                double radius = Math.max(.75, mob.getBbWidth() / 2 + .45);
                for (int i = 0; i < 3; i++) {
                    double angle = age * Math.PI / 10 + i * Math.PI * 2 / 3;
                    points[i] = mob.position().add(Math.cos(angle) * radius, Math.max(.65, mob.getBbHeight() * .46), Math.sin(angle) * radius);
                    facing[i] = new Vec3(0, 1, 0);
                }
                send(mob, points, facing);
                return;
            }
            if (flight.points == null) {
                Vec3 origin = mob.position().add(0, Math.max(.65, mob.getBbHeight() * .46), 0);
                flight.directions = directions(origin, target.getBoundingBox().getCenter(), settings.spread);
                flight.muzzleOrigin = origin;
                double radius = Math.min(settings.range * .5, Math.max(1.1, mob.getBbWidth() / 2 + .5));
                flight.points = new Vec3[3];
                for (int i = 0; i < 3; i++) {
                    Vec3 point = origin.add(flight.directions[i].scale(radius));
                    if (!loaded(level, origin, point)) { cancel(mob); return; }
                    BlockHitResult block = level.clip(new ClipContext(origin, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
                    flight.points[i] = block.getType() == HitResult.Type.MISS ? point : block.getLocation();
                }
                flight.travelled = radius;
            }
            send(mob, flight.points, flight.directions);
            return;
        }
        if (flight.points == null) { cancel(mob); return; }
        double step = Math.min(settings.speed, settings.range - flight.travelled);
        for (int i = 0; i < 3; i++) {
            if (flight.stopped[i]) continue;
            Vec3 from = flight.released ? flight.points[i] : flight.muzzleOrigin;
            Vec3 to = flight.points[i].add(flight.directions[i].scale(step));
            if (!loaded(level, from, to)) { flight.stopped[i] = true; continue; }
            BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
            if (block.getType() != HitResult.Type.MISS) { to = block.getLocation(); flight.stopped[i] = true; }
            Vec3 end = to;
            // Broad phase is a narrow swept segment; clip the actual victim box before damage.
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.12),
                    entity -> entity != mob && entity.isAlive() && !entity.isSpectator() && !mob.isAlliedTo(entity))) {
                Optional<Vec3> hit = victim.getBoundingBox().clip(from, end);
                if ((victim.getBoundingBox().contains(from) || hit.isPresent())
                        && flight.hit.add(victim.getUUID()))
                    victim.hurtServer(level, level.damageSources().mobProjectile(mob, mob), settings.damage);
            }
            flight.points[i] = to;
        }
        flight.travelled += step;
        flight.released = true;
        if (flight.travelled >= settings.range || flight.stopped[0] && flight.stopped[1] && flight.stopped[2]) {
            cancel(mob);
        } else {
            List<Vec3> points = new ArrayList<>(3), facing = new ArrayList<>(3);
            for (int i = 0; i < 3; i++) if (!flight.stopped[i]) {
                points.add(flight.points[i]); facing.add(flight.directions[i]);
            }
            PacketDistributor.sendToPlayersTrackingEntity(mob, new BarbedVolleyPayload(mob.getId(), points, facing));
        }
    }

    private static boolean loaded(ServerLevel level, Vec3 from, Vec3 to) {
        for (int x = (int) Math.floor(Math.min(from.x, to.x)) >> 4; x <= (int) Math.floor(Math.max(from.x, to.x)) >> 4; x++)
            for (int z = (int) Math.floor(Math.min(from.z, to.z)) >> 4; z <= (int) Math.floor(Math.max(from.z, to.z)) >> 4; z++)
                if (!level.hasChunk(x,z)) return false;
        return true;
    }

    private static void send(Mob mob, Vec3[] points, Vec3[] directions) {
        PacketDistributor.sendToPlayersTrackingEntity(mob,
                new BarbedVolleyPayload(mob.getId(), List.of(points), List.of(directions)));
    }
}
