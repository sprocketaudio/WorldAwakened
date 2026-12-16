package net.sprocketgames.worldawakened.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.sprocketgames.worldawakened.network.DetectionPayload;

/** Client-side projection only. Maps are discarded on dimension changes and lost updates expire. */
public final class DetectionOverlay {
    private static DetectionPayload current;
    private static ClientLevel level;
    private static long expires;

    private DetectionOverlay() {}

    public static void receive(DetectionPayload payload) {
        clear();
        var world = Minecraft.getInstance().level;
        if (world == null || !payload.dimension().equals(world.dimension().identifier())) return;
        if (payload.enemies().isEmpty() && payload.elites().isEmpty() && payload.loot().isEmpty()) return;
        level = world;
        current = payload;
        expires = world.getGameTime() + 65;
    }

    public static void clear() {
        current = null;
        level = null;
    }

    private static boolean active() {
        if (current == null) return false;
        if (Minecraft.getInstance().level != level || level.getGameTime() > expires) {
            clear();
            return false;
        }
        return true;
    }

    public static int outline(Entity entity) {
        if (!active() || entity.level() != level || !entity.isAlive()) return 0;
        if (current.elites().contains(entity.getId())) return 0xFFFFBF48;
        return current.enemies().contains(entity.getId()) ? 0xFFFF6262 : 0;
    }

    public static void draw(GuiGraphicsExtractor g) {
        if (!active() || current.loot().isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        BlockPos pos = current.loot().get();
        var delta = pos.getCenter().subtract(mc.player.position());
        double distance = delta.length();
        if (distance > 13) return;

        // A compass needle turns with the player. Elevation is shown separately.
        double angle = Math.atan2(-delta.x, delta.z) - Math.toRadians(mc.player.getYRot());
        Component label = Component.translatable("worldawakened.hud.loot_distance",
                (int) Math.ceil(distance), delta.y > 2 ? "↑" : delta.y < -2 ? "↓" : "");
        int width = mc.font.width(label) + 23;
        int x = g.guiWidth() - width - 7;
        int y = g.guiHeight() - 67;
        g.fill(x, y, x + width, y + 15, 0xBE17131B);
        g.fill(x, y, x + 1, y + 15, 0xFFEFA949);
        int cx = x + 8, cy = y + 7;
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFDB86);
        if (delta.horizontalDistanceSqr() > 0.5) {
            for (int i = 3; i <= 5; i++) {
                int dx = (int) Math.round(Math.sin(angle) * i);
                int dy = (int) -Math.round(Math.cos(angle) * i);
                g.fill(cx + dx, cy + dy, cx + dx + 2, cy + dy + 2, 0xFFFFDB86);
            }
        }
        g.text(mc.font, label, x + 17, y + 4, 0xFFFFE4AD, true);
    }
}
