package net.sprocketgames.worldawakened.client.ascension;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.Direction;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.Motion;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.Sprite;

final class AscensionCanvas {
    final GuiGraphicsExtractor g;
    final AscensionTheme theme;
    final Font font;
    final boolean contrast;
    final int center;

    AscensionCanvas(GuiGraphicsExtractor graphics, AscensionTheme theme, Font font, boolean contrast, int center) {
        g = graphics;
        this.theme = theme;
        this.font = font;
        this.contrast = contrast;
        this.center = center;
    }

    static int color(int rgb, float alpha) {
        return Math.clamp(Math.round(alpha * 255),0,255) << 24 | (rgb & 0xffffff);
    }

    static int mix(int a, int b, float amount) {
        float t = Math.clamp(amount,0,1);
        return (int)((a >> 16 & 255) * (1-t) + (b >> 16 & 255) * t) << 16
                | (int)((a >> 8 & 255) * (1-t) + (b >> 8 & 255) * t) << 8
                | (int)((a & 255) * (1-t) + (b & 255) * t);
    }

    static Component styled(AscensionTheme theme, String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(theme.text().font()));
    }

    record Line(FormattedCharSequence text, int width, int color, float scale) {
        int height() { return (int)Math.ceil(10 * scale); }
    }

    static Line line(Font font, AscensionTheme theme, String text, int maxWidth, int color, float scale) {
        Component component = styled(theme,text);
        int width = font.width(component);
        float size = Math.clamp((float)maxWidth / Math.max(1,width),1,Math.max(1,scale));
        if (width > maxWidth) {
            String cut = font.substrByWidth(component, Math.max(1,maxWidth - 10)).getString();
            component = styled(theme,cut.stripTrailing() + "…");
            width = font.width(component);
        }
        return new Line(component.getVisualOrderText(),width,color,size);
    }

    static Line styledLine(Font font, AscensionTheme theme, Component text, int maxWidth, int color) {
        FormattedText line = text.copy().withStyle(Style.EMPTY.withFont(theme.text().font()));
        if (font.width(line) > maxWidth) {
            Component ellipsis = styled(theme, "…");
            line = FormattedText.composite(font.substrByWidth(line, Math.max(0, maxWidth - font.width(ellipsis))), ellipsis);
        }
        return new Line(net.minecraft.locale.Language.getInstance().getVisualOrder(line), font.width(line), color, 1);
    }

    void line(Line line, int midX, int y, float opacity) {
        if (opacity < 0.016f) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(Math.round(midX - line.width() * line.scale() * 0.5f),y);
        pose.scale(line.scale(),line.scale());
        g.text(font,line.text(),0,0,color(contrast ? 0xffffff : line.color(),opacity),theme.text().shadow() || contrast);
        pose.popMatrix();
    }

    void sprite(String slot, int x, int y, int width, int height, int tint) {
        sprite(theme.textures().get(slot),x,y,width,height,tint);
    }

    // Scaling the middle nine-slice regions keeps a fixed draw count even at ultrawide resolutions.
    void sprite(Sprite image, int x, int y, int w, int h, int tint) {
        if (image == null || w <= 0 || h <= 0 || (tint >>> 24) == 0) return;
        int s = image.slice(), iw = image.width(), ih = image.height();
        if (s == 0 || w == iw && h == ih) {
            g.blit(RenderPipelines.GUI_TEXTURED,image.id(),x,y,0,0,w,h,iw,ih,iw,ih,tint);
            return;
        }
        int d = Math.min(s, Math.min(w/2,h/2));
        for (int row = 0; row < 3; row++) {
            int v = row == 0 ? 0 : row == 1 ? s : ih - s;
            int dy = row == 0 ? 0 : row == 1 ? d : h - d;
            int dh = row == 1 ? h - 2*d : d;
            for (int col = 0; col < 3; col++) {
                int u = col == 0 ? 0 : col == 1 ? s : iw - s;
                int dx = col == 0 ? 0 : col == 1 ? d : w - d;
                int dw = col == 1 ? w - 2*d : d;
                if (dw > 0 && dh > 0) g.blit(RenderPipelines.GUI_TEXTURED,image.id(),x+dx,y+dy,u,v,
                        dw,dh,col == 1 ? iw - 2*s : s,row == 1 ? ih - 2*s : s,iw,ih,tint);
            }
        }
    }

    void panel(Sprite image, int x, int y, int w, int h, int rgb, float alpha) {
        if (image != null) sprite(image,x,y,w,h,color(rgb,alpha));
        else {
            g.fill(x,y,x+w,y+h,color(theme.color("accent"),alpha));
            g.fill(x+1,y+1,x+w-1,y+h-1,color(0x11121c,alpha));
        }
    }

    void outline(int x, int y, int w, int h, int tint) {
        g.fill(x,y,x+w,y+1,tint);
        g.fill(x,y+h-1,x+w,y+h,tint);
        g.fill(x,y+1,x+1,y+h-1,tint);
        g.fill(x+w-1,y+1,x+w,y+h-1,tint);
    }

    /** Clip in local coordinates so wipe edges and highlights follow the moving card. */
    boolean wipe(Motion motion, float t, int w, int h, int tint) {
        if (t >= 1 || !(motion.has(AscensionTheme.Style.WIPE) || motion.has(AscensionTheme.Style.SCANLINE))) return false;
        boolean scan = motion.has(AscensionTheme.Style.SCANLINE);
        int x0 = -4, x1 = w+4, y0 = -4, y1 = h+8;
        int x = Math.round((w+8)*t), y = Math.round((h+12)*t);
        Direction d = motion.direction();
        switch (d) {
            case DOWN -> y1 = y0 + y;
            case UP -> y0 = y1 - y;
            case LEFT -> x0 = x1 - x;
            case RIGHT -> x1 = x0 + x;
        }
        if (scan) {
            int line = switch (d) { case DOWN -> y1; case UP -> y0; case LEFT -> x0; case RIGHT -> x1; };
            if (d == Direction.UP || d == Direction.DOWN) g.fill(0,line,w,line+1,tint);
            else g.fill(line,0,line+1,h,tint);
        }
        g.enableScissor(x0,y0,x1,y1);
        return true;
    }

    void backdrop(int w,int h,long now,float alpha,boolean particles,boolean art,float darkness) {
        var a=theme.ambient();
        g.fill(0,0,w,h,color(theme.color("background"),alpha*(contrast ? .96f : darkness)));
        if (art) {
            sprite("background",0,0,w,h,color(0xffffff,alpha*a.opacity()));
            sprite("overlay",0,0,w,h,color(0xffffff,alpha*a.overlay()));
            sprite("vignette",0,0,w,h,color(0xffffff,alpha*a.vignette()));
        }
        if (particles) sparks(a.particles(),now,a.period(),0,0,w,h,theme.color("particle"),alpha*.75f);
    }

    void sparks(int count, long now, int period, int x, int y, int width, int height, int rgb, float alpha) {
        if (alpha < 0.01f || !theme.textures().containsKey("spark")) return;
        for (int i = 0; i < count; i++) {
            float u = (now % (period + i * 79L)) / (float)(period + i * 79) + i * 0.618034f;
            u -= (int)u;
            int px = x + (i * 137 + i * i * 11 + 9) % width + (int)(Math.sin(i + u * 6.28) * theme.ambient().drift());
            int py = y + (int)(height * (1-u));
            int size = (i % 3) * 2 + 3;
            sprite("spark",px,py,size,size,color(rgb,alpha * (float)Math.sin(u * Math.PI)));
        }
    }

    void burst(int x, int y, int count, float t, int rgb, float alpha) {
        if (t < 0 || t >= 1) return;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996;
            double distance = 10 + (32 + i * 47 % 92) * (1 - (1-t)*(1-t));
            int px = x + (int)(Math.sin(angle)*distance);
            int py = y + (int)(Math.cos(angle)*distance + 14*t*t);
            int size = 4 + i % 8;
            sprite("spark",px-size/2,py-size/2,size,size,color(rgb,alpha*(1-t)));
        }
    }
}
