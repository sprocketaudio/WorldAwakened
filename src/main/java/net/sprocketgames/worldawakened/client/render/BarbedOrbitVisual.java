package net.sprocketgames.worldawakened.client.render;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.sprocketgames.worldawakened.network.GuardOrbitPayload;

/** Three short-lived client visuals follow the server's guard phase. */
public final class BarbedOrbitVisual {
    private static final AtomicInteger IDS = new AtomicInteger(-3_000_000);
    private static final Map<Entity, Spike[]> ORBITS = new WeakHashMap<>();

    private BarbedOrbitVisual() {}

    public static void show(GuardOrbitPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Entity mob = level.getEntity(payload.entity());
        if (mob == null || !mob.isAlive()) return;

        Spike[] orbit = ORBITS.computeIfAbsent(mob, ignored -> new Spike[3]);
        double radius = Math.max(0.75, mob.getBbWidth() * 0.5 + 0.45);
        double height = mob.getY() + mob.getBbHeight() * 0.46;
        for (int i = 0; i < orbit.length; i++) {
            double angle = Math.floorMod(payload.time(), 20) * Math.PI / 10 + i * Math.PI * 2 / orbit.length;
            double x = mob.getX() + Math.cos(angle) * radius;
            double z = mob.getZ() + Math.sin(angle) * radius;
            Spike spike = orbit[i];
            if (spike == null || spike.isRemoved()) {
                spike = new Spike(level, mob, x, height, z);
                spike.setId(IDS.decrementAndGet());
                orbit[i] = spike;
                level.addEntity(spike);
            } else {
                spike.setPos(x, height, z);
            }
            spike.remaining = 2;
        }
    }

    private static final class Spike extends ItemEntity {
        private final WeakReference<Entity> owner;
        private int remaining;

        Spike(ClientLevel level, Entity mob, double x, double y, double z) {
            super(level, x, y, z, new ItemStack(Items.POINTED_DRIPSTONE));
            owner = new WeakReference<>(mob);
            snapTo(x, y, z, 0, 0);
            setNeverPickUp();
        }

        @Override
        public void tick() {
            Entity mob = owner.get();
            if (--remaining <= 0 || mob == null || mob.isRemoved() || !mob.isAlive()) discard();
        }
    }
}
