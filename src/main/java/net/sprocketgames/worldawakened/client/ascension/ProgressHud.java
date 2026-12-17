package net.sprocketgames.worldawakened.client.ascension;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.network.ProgressHudPayload;
import org.lwjgl.glfw.GLFW;
import net.sprocketgames.worldawakened.network.JournalStatus;

public final class ProgressHud {
    private static final KeyMapping JOURNAL = new KeyMapping("key.worldawakened.journal", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, KeyMapping.Category.GAMEPLAY);
    private static final StageBanners<ProgressHudPayload> banners = new StageBanners<>();
    private static JournalStatus status;
    private static int pulse;
    private static ProgressHudPayload pressure;
    private static long receivedAt;
    private static String clock = "";
    private static long clockSecond = -1;

    private ProgressHud() {}

    public static void keys(RegisterKeyMappingsEvent event) { event.register(JOURNAL); }

    public static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(WorldAwakenedConstants.id("progress"), (graphics, delta) -> draw(graphics));
    }

    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        boolean visible = mc.screen == null && !mc.options.hideGui && mc.getOverlay() == null;
        NarrativeClient.tick(visible && banners.current()==null);
        if (visible && pulse>0) pulse--;
        if (!WorldAwakenedClientConfig.SHOW_STAGE_TOASTS.get()) banners.clear();
        if (banners.tick(visible, WorldAwakenedClientConfig.STAGE_SECONDS.get()) && WorldAwakenedClientConfig.ASCENSION_SOUNDS.get()) {
            var sound = SoundEvent.createVariableRangeEvent(WorldAwakenedConstants.id("phase_unlocked"));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1f, 0.5f));
        }
        if (JOURNAL.consumeClick() && mc.screen == null) {
            mc.player.connection.sendCommand("wa journal");
        }
    }

    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        net.sprocketgames.worldawakened.client.render.DetectionOverlay.clear();
        banners.clear();
        NarrativeClient.clear();
        status = null;
        pulse = 0;
        pressure = null;
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }

    public static void receive(ProgressHudPayload message) {
        switch (message.kind()) {
            case "phase" -> {
                if (!WorldAwakenedClientConfig.SHOW_STAGE_TOASTS.get()) return;
                banners.add(message);
            }
            case "pressure", "end" -> {
                pressure = message;
                receivedAt = now();
            }
            default -> pressure = null;
        }
    }

    public static void status(JournalStatus next) {
        if (next.clearBanners() || (status != null && status.unread()>0 && next.unread()==0)) banners.clear();
        if ((WorldAwakenedClientConfig.JOURNAL_UNREAD.get() && (next.unread()+next.stories())>(status==null ? 0 : status.unread()+status.stories()))
                || (WorldAwakenedClientConfig.JOURNAL_PENDING.get() && next.pending()>(status==null ? 0 : status.pending()))) pulse=18;
        NarrativeClient.update(next);
        status = next;
        if (Minecraft.getInstance().screen instanceof JourneyScreen journal) journal.updatePending(next.pending());
    }

    private static Component binding() {
        return JOURNAL.isUnbound() ? Component.translatable("worldawakened.hud.unbound") : JOURNAL.getTranslatedKeyMessage();
    }

    private static void draw(GuiGraphicsExtractor g) {
        net.sprocketgames.worldawakened.client.render.DetectionOverlay.draw(g);
        var phase = banners.current();
        if (phase == null && pressure == null && (status == null || (status.unread()==0 && status.stories()==0 && status.pending()==0))) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null || mc.getOverlay() != null) return;
        int y = 6;
        if (phase != null) y = drawPhase(g, phase, banners.millis()) + 4;
        if (pressure != null && WorldAwakenedClientConfig.SHOW_INVASION_WARNING_OVERLAY.get()) {
            drawPressure(g, y, now() - receivedAt);
            y += 50;
        }
        if (status != null && (status.unread()>0 || status.stories()>0 || status.pending()>0))
            JournalIndicator.draw(g,status,binding().getString(),pulse,y);
    }

    private static int drawPhase(GuiGraphicsExtractor g, ProgressHudPayload p, long age) {
        int center = g.guiWidth() / 2;
        int w = Math.min(346, g.guiWidth() - 18);
        var theme = AscensionThemes.resolve("", p.theme());
        var font = Minecraft.getInstance().font;
        var c = new AscensionCanvas(g, theme, font, Minecraft.getInstance().options.highContrast().get(), center);
        var motion = WorldAwakenedClientConfig.ASCENSION_MOTION.get();
        float alpha = motion == WorldAwakenedClientConfig.Motion.OFF ? 1f
                : Math.clamp(Math.min(age / 320f, (WorldAwakenedClientConfig.STAGE_SECONDS.get()*1000L - age) / 550f), 0f, 1f);
        int y = 6 - (motion == WorldAwakenedClientConfig.Motion.FULL ? Math.round((1 - alpha) * 12) : 0);
        int x = center - w / 2;
        var lines = font.split(p.description(), w - 40);
        int count = Math.min(2, lines.size());
        boolean prompt = WorldAwakenedClientConfig.JOURNAL_PROMPT.get();
        int height = 46 + count * 11 + (prompt ? 13 : 0);
        g.fill(x+3,y+3,x+w-3,y+height-3,AscensionCanvas.color(theme.color("background"),alpha*.91f));
        c.sprite(theme.textures().containsKey("journal_banner") ? "journal_banner" : "trim",x,y,w,height,AscensionCanvas.color(0xffffff,alpha));
        int accent = theme.color("heading");
        c.sprite("spark",x+12,y+18,13,13,AscensionCanvas.color(accent,alpha));
        c.sprite("spark",x+w-25,y+18,13,13,AscensionCanvas.color(accent,alpha));
        c.line(AscensionCanvas.line(font,theme,p.journalTitle().isBlank() ? Component.translatable("worldawakened.journal.title").getString() : p.journalTitle(),
                w-60,accent,1),center,y+9,alpha);
        c.line(AscensionCanvas.line(font,theme,p.title().getString(),w-60,theme.color("title"),1.35f),center,y+22,alpha);
        for (int i=0; i<count; i++) {
            var line = lines.get(i);
            g.text(font,line,center-font.width(line)/2,y+37+i*11,AscensionCanvas.color(c.contrast ? 0xffffff : theme.color("description"),alpha),true);
        }
        if (prompt) {
            var text = JOURNAL.isUnbound() ? Component.translatable("worldawakened.hud.command")
                    : Component.translatable("worldawakened.hud.read",binding());
            c.line(AscensionCanvas.line(font,theme,text.getString(),w-30,accent,1),center,y+height-18,alpha);
        }
        return y + height;
    }

    static String timer(long millis) {
        long seconds = Math.max(0L, (millis + 999) / 1000);
        if (seconds != clockSecond) {
            clockSecond = seconds;
            clock = seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
        }
        return clock;
    }

    static void drawPressure(GuiGraphicsExtractor g, int y, long age) {
        var p = pressure;
        if (p == null) return;
        boolean end = p.kind().equals("end");
        if (age >= (end ? 4500 : p.endMillis())) {
            pressure = null;
            return;
        }
        boolean warning = age < p.warningMillis();
        var theme = AscensionThemes.resolve("",p.theme());
        var font = Minecraft.getInstance().font;
        int x = 6, w = Math.min(202,g.guiWidth()-12);
        int accent = theme.color(end ? "positive" : warning ? "heading" : "negative");
        int h = end ? 31 : 46;
        g.fill(x,y,x+w,y+h,0xdb090e17);
        g.fill(x,y,x+2,y+h,0xff000000|accent);
        long left = (warning ? p.warningMillis() : p.endMillis()) - age;
        String time = end ? "" : timer(left);
        String label = Component.translatable("worldawakened.hud." + (end ? "end" : warning ? "warning" : "active")).getString();
        g.text(font,label,x+8,y+5,0xff000000|accent,true);
        g.text(font,time,x+w-font.width(time)-6,y+5,0xfff4f6f9,true);
        g.text(font,font.plainSubstrByWidth(p.title().getString(),w-15),x+8,y+17,0xffffffff,true);
        if (!end) {
            g.text(font,font.plainSubstrByWidth(p.description().getString(),w-15),x+8,y+29,0xffced9dc,true);
            double fraction = (double) left / Math.max(1,warning ? p.warningMillis() : p.durationMillis());
            g.fill(x+2,y+h-2,x+2+(int)((w-2)*Math.clamp(fraction,0,1)),y+h,0xff000000|accent);
        }
    }

    static Component eventSummary() {
        if (pressure == null || pressure.kind().equals("end")) return Component.empty();
        long age = now()-receivedAt;
        if (age >= pressure.endMillis()) return Component.empty();
        boolean warning = age < pressure.warningMillis();
        return Component.translatable("worldawakened.hud." + (warning ? "warning" : "active")).append("  ")
                .append(pressure.title()).append("  " + timer((warning ? pressure.warningMillis() : pressure.endMillis()) - age));
    }
}
