package net.sprocketgames.worldawakened.progression;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionRewardEffects;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance;
import net.sprocketgames.worldawakened.network.DetectionPayload;

/** No changes to shared glow flags, teams, loot generation or container contents. */
public final class PlayerDetection {
    private static final int RANGE = 16;
    private static final int LOOT_RANGE = 12;
    private static final EntityTypeTest<Entity, Mob> MOBS = EntityTypeTest.forClass(Mob.class);
    private final WeakHashMap<ServerPlayer, DetectionPayload> last = new WeakHashMap<>();

    public void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || (player.tickCount + player.getId()) % 10 != 0) return;
        boolean enabled = player.isAlive() && !player.isSpectator()
                && WorldAwakenedFeatureGates.modEnabled() && WorldAwakenedFeatureGates.ascensionEnabled();
        boolean hostile = enabled && WorldAwakenedAscensionRewardEffects.bonus(player, "hostile_wall_sense") > 0;
        boolean elite = enabled && WorldAwakenedAscensionRewardEffects.bonus(player, "elite_detection") > 0;
        boolean loot = enabled && WorldAwakenedAscensionRewardEffects.bonus(player, "loot_detection") > 0;
        if (!hostile && !elite && !loot && !last.containsKey(player)) return;
        if (player.connection == null || !player.connection.hasChannel(DetectionPayload.TYPE)) return;

        DetectionPayload next = sample(player, hostile, elite, loot);
        DetectionPayload old = last.get(player);
        boolean empty = next.enemies().isEmpty() && next.elites().isEmpty() && next.loot().isEmpty();
        if (empty) {
            if (old == null) return;
            last.remove(player);
        } else {
            if (next.equals(old) && (player.tickCount + player.getId()) % 40 != 0) return;
            last.put(player, next);
        }
        PacketDistributor.sendToPlayer(player, next);
    }

    static DetectionPayload sample(ServerPlayer player, boolean hostile, boolean elite, boolean loot) {
        List<Integer> enemies = new ArrayList<>(), elites = new ArrayList<>();
        if (hostile || elite) {
            List<Mob> nearby = new ArrayList<>();
            player.level().getEntities(MOBS, player.getBoundingBox().inflate(RANGE),
                    mob -> mob.isAlive() && !mob.isAlliedTo(player) && !mob.isInvisibleTo(player)
                            && mob.distanceToSqr(player) <= RANGE * RANGE
                            && (hostile && mob instanceof Enemy || elite && mutated(mob)), nearby, 64);
            nearby.sort(Comparator.<Mob>comparingDouble(mob -> mob.distanceToSqr(player)).thenComparingInt(Entity::getId));
            for (Mob mob : nearby) {
                if (elite && mutated(mob)) {
                    if (elites.size() < DetectionPayload.LIMIT) elites.add(mob.getId());
                } else if (enemies.size() < DetectionPayload.LIMIT) enemies.add(mob.getId());
            }
        }
        return new DetectionPayload(player.level().dimension().identifier(), List.copyOf(enemies),
                List.copyOf(elites), loot ? nearestLoot(player) : Optional.empty());
    }

    private static boolean mutated(Mob mob) {
        return mob.getPersistentData().contains(WorldAwakenedMutationProvenance.WA_MUTATION_RARITY)
                || !mob.getPersistentData().getListOrEmpty(WorldAwakenedMutationProvenance.WA_MUTATION_IDS).isEmpty();
    }

    private static Optional<BlockPos> nearestLoot(ServerPlayer player) {
        BlockPos origin = player.blockPosition();
        BlockPos best = null;
        double distance = LOOT_RANGE * LOOT_RANGE;
        var source = player.level().getChunkSource();
        for (int x = (origin.getX() - LOOT_RANGE) >> 4; x <= (origin.getX() + LOOT_RANGE) >> 4; x++) {
            for (int z = (origin.getZ() - LOOT_RANGE) >> 4; z <= (origin.getZ() + LOOT_RANGE) >> 4; z++) {
                var chunk = source.getChunkNow(x, z);
                if (chunk == null) continue;
                int remaining = 128;
                for (var be : chunk.getBlockEntities().values()) {
                    if (--remaining < 0) break;
                    if (!(be instanceof RandomizableContainer container) || be.isRemoved() || container.getLootTable() == null) continue;
                    BlockPos pos = be.getBlockPos();
                    double d = pos.distToCenterSqr(player.position());
                    if (d < distance || (d == distance && (best == null || pos.compareTo(best) < 0))) {
                        best = pos;
                        distance = d;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
