package net.sprocketgames.worldawakened.client.ascension;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;

/** Derives a white edge mask from button artwork once per resource reload. */
final class JournalButtonGlow {
    static final int PADDING = 3;
    private static Map<AscensionTheme.Sprite, AscensionTheme.Sprite> masks = Map.of();

    private JournalButtonGlow() {}

    static AscensionTheme.Sprite forTheme(AscensionTheme theme) {
        return forButton(theme,theme.textures().get("button"));
    }

    static AscensionTheme.Sprite forButton(AscensionTheme theme, AscensionTheme.Sprite button) {
        if (java.util.Objects.equals(button,theme.textures().get("button"))) {
            var custom = theme.textures().get("journal_button_glow");
            if (custom != null) return custom;
        }
        return button == null ? null : masks.get(button);
    }

    static void reload(Iterable<AscensionTheme> themes, ResourceManager resources, TextureManager textures) {
        masks.values().forEach(mask -> textures.release(mask.id()));
        var next = new HashMap<AscensionTheme.Sprite, AscensionTheme.Sprite>();
        var buttons = new java.util.LinkedHashSet<AscensionTheme.Sprite>();
        for (var theme : themes) {
            if (!theme.textures().containsKey("journal_button_glow")) buttons.add(theme.textures().get("button"));
            for (String state : java.util.List.of("normal","hovered","pressed")) {
                buttons.add(theme.state(state).textures().get("button"));
            }
        }
        for (var button : buttons) {
            if (button == null || next.containsKey(button)) continue;
            // Bound work for unusually large textures. Packs can supply a dedicated glow.
            if ((long) button.width() * button.height() > 262_144) continue;
            try (var input = resources.open(button.id()); var source = NativeImage.read(input)) {
                if (source.getWidth() != button.width() || source.getHeight() != button.height()) continue;
                int width = source.getWidth() + 2 * PADDING;
                int height = source.getHeight() + 2 * PADDING;
                var edge = new NativeImage(width,height,false);
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        edge.setPixel(x,y,edgeAlpha(source,x-PADDING,y-PADDING) << 24 | 0xffffff);
                    }
                }
                Identifier id = WorldAwakenedConstants.id("generated/journal_button_glow/" + next.size());
                textures.register(id,new DynamicTexture(id::toString,edge));
                int slice = button.slice() == 0 ? 0 : button.slice() + PADDING;
                next.put(button,new AscensionTheme.Sprite(id,width,height,slice));
            } catch (IOException | RuntimeException error) {
                AscensionThemes.warnMissing(button.id().toString());
            }
        }
        masks = java.util.Collections.unmodifiableMap(next);
    }

    private static int edgeAlpha(NativeImage source,int x,int y) {
        int alpha = alphaAt(source,x,y);
        if (alpha >= 128) {
            int inner = Math.min(Math.min(alphaAt(source,x-1,y),alphaAt(source,x+1,y)),
                    Math.min(alphaAt(source,x,y-1),alphaAt(source,x,y+1)));
            return Math.max(0,alpha-inner);
        }
        int glow = 0;
        for (int dy=-PADDING;dy<=PADDING;dy++) {
            for (int dx=-PADDING;dx<=PADDING;dx++) {
                int distance = dx*dx+dy*dy;
                if (distance==0 || distance>9) continue;
                int strength = distance<=2 ? 230 : distance<=5 ? 130 : 55;
                glow = Math.max(glow,alphaAt(source,x+dx,y+dy)*strength/255);
            }
        }
        return glow;
    }

    private static int alphaAt(NativeImage source,int x,int y) {
        return x<0 || y<0 || x>=source.getWidth() || y>=source.getHeight() ? 0 : source.getPixel(x,y) >>> 24;
    }

    static void draw(AscensionCanvas canvas,AscensionTheme.Sprite mask,int x,int y,int w,int h,int color,float alpha) {
        if (mask != null) {
            canvas.sprite(mask,x-PADDING,y-PADDING,w+2*PADDING,h+2*PADDING,AscensionCanvas.color(color,alpha));
        } else {
            // Match the plain fallback button with chamfered tips when no texture is available.
            int tint = AscensionCanvas.color(color,alpha);
            canvas.g.fill(x+3,y-1,x+w-3,y,tint);
            canvas.g.fill(x+3,y+h,x+w-3,y+h+1,tint);
            for (int inset=0;inset<3;inset++) {
                int edge = 2-inset;
                canvas.g.fill(x+edge,y+inset,x+edge+1,y+inset+1,tint);
                canvas.g.fill(x+w-edge-1,y+inset,x+w-edge,y+inset+1,tint);
                canvas.g.fill(x+edge,y+h-inset-1,x+edge+1,y+h-inset,tint);
                canvas.g.fill(x+w-edge-1,y+h-inset-1,x+w-edge,y+h-inset,tint);
            }
            canvas.g.fill(x-1,y+3,x,y+h-3,tint);
            canvas.g.fill(x+w,y+3,x+w+1,y+h-3,tint);
        }
    }
}
