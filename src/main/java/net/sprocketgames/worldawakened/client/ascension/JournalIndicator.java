package net.sprocketgames.worldawakened.client.ascension;

import static net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;
import net.sprocketgames.worldawakened.network.JournalStatus;

final class JournalIndicator {
    private JournalIndicator() {}

    record Point(int x, int y) {}

    static Point anchor(Position position, int width, int height, int w, int dx, int dy,
            boolean offhandLeft, boolean offhandRight, boolean effects, int reservedTop) {
        boolean left = position == Position.LEFT_OF_HOTBAR;
        int gap = (left ? offhandLeft : offhandRight) ? 124 : 96;
        int x = switch (position) {
            case LEFT_OF_HOTBAR -> width/2-gap-w;
            case RIGHT_OF_HOTBAR -> width/2+gap;
            case TOP_RIGHT, BOTTOM_RIGHT -> width-w-5;
            default -> 5;
        };
        int y = switch (position) {
            case TOP_LEFT -> Math.max(5, reservedTop);
            case TOP_RIGHT -> Math.max(effects ? 57 : 5, reservedTop);
            case BOTTOM_LEFT, BOTTOM_RIGHT -> height-27;
            default -> height-23;
        };
        if (y >= height-28 && (x < 2 || x+w > width-2 || (x+w > width/2-(offhandLeft?122:92)
                && x < width/2+(offhandRight?122:92)))) {
            x = left || position == Position.BOTTOM_LEFT ? 4 : width-w-4;
            y = height-79;
        }
        return new Point(Math.clamp(x+dx,2,width-w-2),Math.clamp(y+dy,2,height-24));
    }

    static void draw(GuiGraphicsExtractor g, JournalStatus status, String binding, int pulse, int reservedTop) {
        if (status == null || JOURNAL_POSITION.get() == Position.DISABLED) return;
        boolean unread = (status.unread()>0 || status.stories()>0) && JOURNAL_UNREAD.get();
        boolean pending = status.pending()>0 && JOURNAL_PENDING.get();
        if (!unread && !pending) return;
        var mc = Minecraft.getInstance();
        var font = mc.font;
        var theme = AscensionThemes.resolve("",status.theme());
        int label = JOURNAL_KEY.get() ? Math.min(72,font.width(AscensionCanvas.styled(theme,binding))) : 0;
        int w = label == 0 ? 24 : 30+label;
        boolean offhand = !mc.player.getOffhandItem().isEmpty();
        boolean left = mc.player.getMainArm() == HumanoidArm.RIGHT;
        var point = anchor(JOURNAL_POSITION.get(),g.guiWidth(),g.guiHeight(),w,JOURNAL_X.get(),JOURNAL_Y.get(),
                offhand && left,offhand && !left,!mc.player.getActiveEffects().isEmpty(),reservedTop);
        int x = point.x(), y = point.y();
        var c = new AscensionCanvas(g,theme,font,mc.options.highContrast().get(),x+w/2);
        if (pulse > 0 && JOURNAL_PULSE.get() && ASCENSION_MOTION.get() == Motion.FULL) {
            float strength = (float)Math.sin(Math.PI*pulse/18);
            c.outline(x-1,y-1,w+2,24,AscensionCanvas.color(theme.color("heading"),strength));
        }
        if (theme.textures().containsKey("journal_panel")) c.sprite("journal_panel",x,y,w,22,-1);
        else {
            g.fill(x,y+1,x+w,y+21,0xd9000000|theme.color("background"));
            c.outline(x+1,y+1,w-2,20,0x88000000|theme.color("heading"));
        }
        if (theme.textures().containsKey("journal_icon")) c.sprite("journal_icon",x+3,y+3,16,16,-1);
        else book(g,x+3,y+3,theme.color("heading"));
        if (unread) badge(g,c,theme,x+15,y,false);
        if (pending) badge(g,c,theme,x+15,y+12,true);
        if (label>0) c.line(AscensionCanvas.line(font,theme,binding,label,theme.color("title"),1),x+26+label/2,y+7,1);
    }

    // Pixel-aligned closed codex, with contrasting spine, page block and ribbon.
    private static void book(GuiGraphicsExtractor g,int x,int y,int accent) {
        g.fill(x+1,y+1,x+15,y+15,0xff181520);
        g.fill(x+2,y+2,x+14,y+14,0xff674539);
        g.fill(x+4,y+11,x+14,y+14,0xffad8763);
        g.fill(x+4,y+11,x+13,y+13,0xffffedbc);
        g.fill(x+3,y+2,x+14,y+10,0xff995d3e);
        g.fill(x+4,y+3,x+13,y+9,0xff52324a);
        g.fill(x+2,y+2,x+4,y+12,0xffbd8052);
        g.fill(x+5,y+2,x+6,y+10,0xff352035);
        g.fill(x+7,y+5,x+12,y+7,0xff000000|accent);
        g.fill(x+9,y+10,x+11,y+16,0xffb53145);
        g.fill(x+9,y+10,x+10,y+14,0xffff6960);
    }

    static void badge(GuiGraphicsExtractor g, AscensionCanvas c, AscensionTheme theme, int x, int y, boolean pending) {
        String key = pending ? "journal_pending" : "journal_unread";
        int tint = 0xff000000 | theme.color(key);
        if (theme.textures().containsKey(key)) {
            c.sprite(key,x,y,9,9,tint);
        } else if (pending) {
            for (int i=-4;i<=4;i++) {
                int half = 4-Math.abs(i);
                g.fill(x+4-half,y+4+i,x+5+half,y+5+i,0xff20132c);
                if (half>0) g.fill(x+5-half,y+4+i,x+4+half,y+5+i,tint);
            }
            g.fill(x+4,y+3,x+5,y+6,0xffffffff);
        } else {
            g.fill(x+1,y,x+8,y+9,0xff291c0d);
            g.fill(x,y+1,x+9,y+8,0xff291c0d);
            g.fill(x+1,y+1,x+8,y+8,tint);
            g.fill(x+4,y+2,x+5,y+5,0xff34200c);
            g.fill(x+4,y+6,x+5,y+7,0xff34200c);
        }
    }
}
