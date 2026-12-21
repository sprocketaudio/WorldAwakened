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
        net.sprocketgames.worldawakened.client.render.BarbedVolleyVisual.tick();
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
        net.sprocketgames.worldawakened.client.render.BarbedVolleyVisual.clear();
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
            case "pressure", "end", "success", "failure" -> {
                pressure = message;
                receivedAt = now();
            }
            default -> pressure = null;
        }
    }

    public static void status(JournalStatus next) {
        if (next.clearBanners()) banners.clear();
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
        if (phase != null) {
            y = drawPhase(g, phase, banners.millis()) + 4;
            banners.drawn();
        }
        if (pressure != null && WorldAwakenedClientConfig.SHOW_INVASION_WARNING_OVERLAY.get()) {
            y = drawPressure(g, y, now() - receivedAt);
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

    record PressureLayout(int pad, int titleY, int detailY, int barY, int height) {
        static PressureLayout measure(int width, int icon, int bar, int row, int titleRow,
                                      int frameSlice, int backgroundSlice, boolean end) {
            // Keep room for the timer even on narrow panels with oversized artwork.
            int pad = Math.clamp(Math.max(frameSlice, backgroundSlice) + 2, 7, Math.min(32, width / 6));
            int detailY = pad + row + titleRow;
            int bottom = Math.max(pad + icon, detailY + (end ? 0 : row));
            int barY = bottom + (!end && bar > 0 ? 3 : 0);
            return new PressureLayout(pad, pad + row, detailY, barY, barY + (end ? 0 : bar) + pad);
        }
    }

    static int drawPressure(GuiGraphicsExtractor g, int y, long age) {
        var p = pressure;
        if (p == null) return y;
        boolean end = !p.kind().equals("pressure");
        boolean warning = !end && age < p.warningMillis();
        String state = end ? (p.kind().equals("failure") ? "failure" : "success") : warning ? "warning" : "active";
        var theme = AscensionThemes.resolve("",p.theme());
        var hud = theme.pressureHud().get(state);
        if (age >= (end ? hud.hold() : p.endMillis())) {
            pressure = null;
            return y;
        }
        var font = Minecraft.getInstance().font;
        var canvas = new AscensionCanvas(g,theme,font,false,0);
        int w = hud.width();
        int row = (int)Math.ceil(hud.bodyScale()*11);
        var images = hud.sprites();
        var frame = images.get("frame");
        var background = images.get("background");
        var layout = PressureLayout.measure(w,hud.iconSize(),hud.barHeight(),row,
                (int)Math.ceil(hud.titleScale()*11),frame == null ? 0 : frame.slice(),
                background == null ? 0 : background.slice(),end);
        int h = layout.height(), pad = layout.pad(), right = w-pad;
        float scale = Math.min(hud.scale(),Math.min((g.guiWidth()-12f)/w,(g.guiHeight()-12f)/h));
        if (scale <= 0) return y;
        int width = Math.round(w*scale), height = Math.round(h*scale);
        String anchor = hud.anchor();
        int x = anchor.endsWith("left") ? 6 : anchor.endsWith("right") ? g.guiWidth()-width-6 : (g.guiWidth()-width)/2;
        int top = anchor.startsWith("bottom") ? g.guiHeight()-height-44 :
                anchor.equals("center") ? (g.guiHeight()-height)/2 : y;
        x = Math.clamp(x+hud.x(),0,g.guiWidth()-width);
        top = Math.clamp(top+hud.y(),0,g.guiHeight()-height);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x,top);
        pose.scale(scale,scale);
        g.fill(0,0,w,h,0xe6000000|hud.background());
        canvas.sprite(background,0,0,w,h,-1);
        canvas.sprite(frame,0,0,w,h,-1);

        var icon = images.get("icon");
        var id = p.icon().isEmpty() ? null : net.minecraft.resources.Identifier.tryParse(p.icon());
        if (id!=null && id.getPath().endsWith(".png")) icon = new AscensionTheme.Sprite(id,1,1,0);
        int inset = pad;
        if (icon!=null && hud.iconSize()>0) {
            canvas.sprite(icon,pad,(layout.barY()-hud.iconSize()+pad)/2,hud.iconSize(),hud.iconSize(),-1);
            inset += hud.iconSize()+5;
        }
        long left = (warning ? p.warningMillis() : p.endMillis())-age;
        String clock = end ? "" : timer(left);
        String label = hud.label().isBlank() ? Component.translatableWithFallback("worldawakened.hud."+state,
                state.equals("failure") ? "Event failed" : state.equals("success") ? "Event complete" :
                        state.equals("warning") ? "Warning" : "Active").getString() : Component.translatableWithFallback(hud.label(),hud.label()).getString();
        var style = net.minecraft.network.chat.Style.EMPTY.withFont(hud.font());
        int clockWidth = (int)Math.ceil(font.width(Component.literal(clock).withStyle(style))*hud.bodyScale());
        hudText(g,hud,label,inset,pad,right-inset-clockWidth-(end ? 0 : 5),hud.accent(),hud.bodyScale());
        hudText(g,hud,clock,right-clockWidth,pad,clockWidth+1,hud.timer(),hud.bodyScale());
        hudText(g,hud,p.title().getString(),inset,layout.titleY(),right-inset,hud.title(),hud.titleScale());
        if (!end) {
            hudText(g,hud,p.description().getString(),inset,layout.detailY(),right-inset,hud.body(),hud.bodyScale());
            double fraction = p.progress()>=0 ? p.progress() : (double)left/Math.max(1,warning?p.warningMillis():p.durationMillis());
            int bar = hud.barHeight(), by = layout.barY(), fill = (int)((right-pad)*Math.clamp(fraction,0,1));
            if (bar>0) {
                if (images.containsKey("track")) canvas.sprite(images.get("track"),pad,by,right-pad,bar,-1);
                else g.fill(pad,by,right,by+bar,0x99000000);
                if (images.containsKey("fill")) canvas.sprite(images.get("fill"),pad,by,fill,bar,-1);
                else g.fill(pad,by,pad+fill,by+bar,0xff000000|hud.accent());
            }
        }
        pose.popMatrix();
        return top < y+height ? Math.max(y,top+height+4) : y;
    }

    private static void hudText(GuiGraphicsExtractor g, AscensionTheme.Hud hud, String text,int x,int y,int width,int color,float scale) {
        if (width<=0 || text.isBlank()) return;
        var font = Minecraft.getInstance().font;
        var style = net.minecraft.network.chat.Style.EMPTY.withFont(hud.font());
        var line = Component.literal(text).withStyle(style);
        if (font.width(line)*scale>width)
            line = Component.literal(font.substrByWidth(line,Math.max(1,(int)(width/scale)-10)).getString()+"…").withStyle(style);
        g.pose().pushMatrix();
        g.pose().translate(x,y);
        g.pose().scale(scale,scale);
        g.text(font,line,0,0,0xff000000|color,hud.shadow());
        g.pose().popMatrix();
    }

    static Component eventSummary() {
        if (pressure == null || !pressure.kind().equals("pressure")) return Component.empty();
        long age = now()-receivedAt;
        if (age >= pressure.endMillis()) return Component.empty();
        boolean warning = age < pressure.warningMillis();
        return Component.translatable("worldawakened.hud." + (warning ? "warning" : "active")).append("  ")
                .append(pressure.title()).append("  " + timer((warning ? pressure.warningMillis() : pressure.endMillis()) - age));
    }
}
