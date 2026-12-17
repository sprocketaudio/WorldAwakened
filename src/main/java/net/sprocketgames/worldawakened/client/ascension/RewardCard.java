package net.sprocketgames.worldawakened.client.ascension;

import static net.sprocketgames.worldawakened.client.ascension.AscensionCanvas.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.sprocketgames.worldawakened.client.ascension.AscensionLayout.Box;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.*;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice;

final class RewardCard {
    private record Row(Line line, int y) {}
    private final AscensionAnimation.Channel hover = new AscensionAnimation.Channel();
    private final AscensionAnimation.Channel selection = new AscensionAnimation.Channel();
    private final AscensionTheme theme;
    private final Treatment rarity;
    private final int rgb, frame, iconY, iconSize, dividerY, contentWidth;
    private final List<Row> labels = new ArrayList<>();
    final List<net.minecraft.util.FormattedCharSequence> extraEffects = new ArrayList<>();
    private final Sprite icon;
    private final ItemStack item;
    private float lift, scale = 1;
    boolean revealed;

    RewardCard(Font font, AscensionTheme theme, AscensionLayout layout, Choice choice) {
        this.theme = theme;
        rarity = theme.rarity(choice.rarityId());
        int accent = rarity.color() >= 0 ? rarity.color() : choice.rarityColor();
        rgb = accent < 0 ? theme.color("accent") : accent;
        int w = layout.cardWidth(), h = layout.cardHeight();
        contentWidth = w - 2 * Math.min(w/7,theme.layout().padding());
        int preferredFrame = Math.min(Math.min(theme.layout().frame(),w-30),Math.max(32,h-125));
        frame = choice.effects().size()>=3 ? Math.min(preferredFrame,Math.max(32,h-164)) : preferredFrame;
        iconSize = Math.min(theme.layout().icon(), Math.round(frame*0.59f));
        iconY = frame/2 + (h >= 180 ? 25 : 20) + Math.clamp(theme.layout().iconOffset(),-3,Math.max(0,(h-175)/3));
        if (!choice.rarityLabel().isBlank()) {
            labels.add(new Row(line(font,theme,choice.rarityLabel(),w-36,mix(rgb,0xffffff,0.45f),1),h >= 180 ? 12 : 9));
        }
        int y = iconY + frame/2 + (h >= 180 ? 7 : 4);
        Line name = line(font,theme,choice.name(),contentWidth,theme.color("name"),theme.text().nameScale());
        labels.add(new Row(name,y));
        dividerY = y + name.height() + (h >= 180 ? 4 : 1);
        y = dividerY + (h >= 180 ? 13 : 8);
        int maxY = h - 15;
        List<Line> benefits = new ArrayList<>();
        for (var effect : choice.effects()) {
            String key = effect.polarity() > 0 ? "positive" : effect.polarity() < 0 ? "negative" : "neutral";
            wrap(benefits,font,theme,effect.text(),contentWidth,theme.color(key),theme.text().bodyScale());
        }
        List<Line> description = new ArrayList<>();
        boolean flavour = !choice.flavour().getString().isBlank();
        wrap(description,font,theme,flavour ? choice.flavour() : choice.descriptionText(),contentWidth,
                theme.color(flavour ? "flavour" : "description"),theme.text().bodyScale());
        int needed = benefits.stream().mapToInt(Line::height).sum() + description.stream().mapToInt(Line::height).sum();
        if (needed > 0 && needed < maxY - y - 12) y += Math.min(6, (maxY - y - needed - 10)/3);
        int descriptionGap = h >= 180 ? 8 : 3;
        boolean overflow = y + needed + (description.isEmpty() ? 0 : descriptionGap) > maxY;
        boolean hiddenEffects = benefits.stream().mapToInt(Line::height).sum() + y > maxY;
        if (hiddenEffects) {
            for (var effect : choice.effects()) {
                extraEffects.addAll(font.split(effect.text(),Math.min(270,layout.width()-44)));
            }
        }
        if (hiddenEffects) maxY -= 10;
        for (Line benefit : benefits) {
            if (y + benefit.height() > maxY) break;
            labels.add(new Row(benefit,y));
            y += benefit.height();
        }
        y += descriptionGap;
        if (!hiddenEffects) for (Line detail : description) {
            if (y + detail.height() > maxY) break;
            labels.add(new Row(detail,y));
            y += detail.height();
        }

        if (hiddenEffects) {
            String more = Component.translatable("worldawakened.ascension.more_effects",choice.effects().size()).getString();
            labels.add(new Row(line(font,theme,more,contentWidth,theme.color("heading"),1),maxY));
        } else if (overflow && y<=maxY) {
            labels.add(new Row(line(font,theme,"…",contentWidth,theme.color("description"),1),maxY));
        }

        ItemStack stack = ItemStack.EMPTY;
        Sprite image = theme.textures().get("fallback");
        String source = choice.icon();
        if (theme != AscensionThemes.SAFE && !source.isBlank()) {
            if (source.startsWith("item:")) {
                Identifier id = Identifier.tryParse(source.substring(5));
                if (id != null) stack = BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
                if (stack.isEmpty()) AscensionThemes.warnMissing(source);
            } else if (source.startsWith("texture:")) {
                Identifier id = Identifier.tryParse(source.substring(8));
                if (id != null && id.getPath().endsWith(".png")
                        && Minecraft.getInstance().getResourceManager().getResource(id).isPresent()) {
                    image = new Sprite(id,1,1,0);
                } else AscensionThemes.warnMissing(source);
            }
        }
        item = stack;
        icon = image;
    }

    static void wrap(List<Line> dest, Font font, AscensionTheme theme, Component text, int width, int rgb, float scale) {
        var styled = text.copy().withStyle(style -> style.withFont(theme.text().font()));
        if (!text.getString().isBlank()) for (var row : font.split(styled,(int)(width/scale))) {
            dest.add(new Line(row,font.width(row),rgb,scale));
        }
    }

    boolean hit(Box box, double mx, double my, boolean held) {
        return box.contains(mx,my,scale,lift) || held && box.contains(mx,my);
    }

    private Sprite sprite(String slot, Treatment state) {
        return state.textures().getOrDefault(slot,rarity.textures().getOrDefault(slot,theme.textures().get(slot)));
    }

    int accent() { return rgb; }

    void drawDetailIcon(AscensionCanvas c, int centerY, int frameSize) {
        Treatment normal = theme.state("normal");
        int halo = Math.round(frameSize * 1.5f);
        int edge = mix(rgb,0xffffff,0.38f);
        c.sprite(sprite("halo",normal),c.center-halo/2,centerY-halo/2,halo,halo,color(rgb,0.55f));
        c.sprite(sprite("frame",normal),c.center-frameSize/2,centerY-frameSize/2,frameSize,frameSize,color(edge,1));
        drawIcon(c,(float)c.center,centerY,Math.min(theme.layout().icon(),Math.round(frameSize*0.59f)),edge,1);
    }

    private void drawIcon(AscensionCanvas c, float centerX, int iy, int size, int edge, float opacity) {
        if (item.isEmpty()) {
            if (icon != null) c.sprite(icon,(int)(centerX-size/2f),iy-size/2,size,size,color(0xffffff,opacity));
            else c.g.text(c.font,"✦",(int)centerX-4,iy-4,color(edge,opacity),true);
        } else if (opacity > .4f) {
            var pose = c.g.pose();
            pose.pushMatrix();
            pose.translate(centerX - size/2f,iy-size/2f);
            pose.scale(size/16f,size/16f);
            c.g.item(item,0,0);
            pose.popMatrix();
        }
    }

    private static float transform(Motion motion, float t, Style style) {
        if (!motion.has(style)) return 0;
        return t * (style == Style.SCALE ? motion.scale()-1 : motion.distance());
    }

    void draw(AscensionCanvas c, Box box, int slot, boolean focused, boolean selected, boolean dim,
            boolean waiting, AscensionAnimation animation, long now, boolean particles) {
        boolean win = animation.celebrating() && selected;
        String stage = !animation.celebrating() ? "reveal" : win ? "ascend" : "depart";
        Motion transition = theme.motion(stage);
        float progress = animation.phase(stage,now,slot);
        float visible = stage.equals("depart") ? 1-progress : progress;
        Motion exit = theme.motion("exit");
        float opacity = win ? exit.alpha(1-animation.phase("exit",now,0)) : transition.alpha(visible);
        if (visible <= 0 && !win || opacity < 0.01f) return;
        Motion over = theme.motion("hover"), choose = theme.motion("select");
        float hot = hover.value(now,focused && !waiting,over,!animation.full);
        float active = selection.value(now,selected,choose,!animation.full);
        float strength = Math.max(hot,active);
        float dx = 0, dy = 0;
        int w = box.w(), h = box.h();
        scale = 1;
        lift = 0;
        if (animation.full) {
            lift = Math.min(6,Math.max(transform(over,hot,Style.LIFT),transform(choose,active,Style.LIFT)));
            scale += Math.min(0.04f,Math.max(transform(over,hot,Style.SCALE),transform(choose,active,Style.SCALE)));
            if (win) {
                dx = (c.center - box.cx()) * progress;
                scale += Math.min(0.12f,transform(transition,progress,Style.SCALE));
                lift *= 1 - progress;
            } else {
                scale += transform(transition,1-visible,Style.SCALE);
                dy = transform(transition,1-visible,Style.LIFT);
                float slide = transform(transition,1-visible,Style.SLIDE);
                switch (transition.direction()) {
                    case UP -> dy += slide;
                    case DOWN -> dy -= slide;
                    case LEFT -> dx += slide;
                    case RIGHT -> dx -= slide;
                }
            }
        } else if (win) dx = c.center - box.cx();
        var pose = c.g.pose();
        pose.pushMatrix();
        pose.translate(box.cx()+dx,box.cy()+dy-lift);
        pose.scale(scale,scale);
        pose.translate(-w/2f,-h/2f);
        boolean clipped = animation.full && !win && c.wipe(transition,visible,w,h,color(rgb,opacity));
        Treatment normal = theme.state("normal");
        Treatment state = theme.state(win ? "confirmed" : selected ? "selected" : waiting ? "disabled" : focused ? "hovered" : "normal");
        float glow = Math.max(rarity.glow(), normal.glow());
        glow += (theme.state("hovered").glow()-normal.glow())*hot*(1-active)
                + (theme.state("selected").glow()-normal.glow())*active;
        if (win) glow += (state.glow()-glow)*progress;
        float wave = animation.full ? (float)Math.sin(now*6.283185/theme.ambient().period()+slot) : 0;
        if (animation.full && transition.has(Style.ILLUMINATE)) glow += 0.4f*(float)Math.sin(Math.PI*progress);
        if (animation.full && (over.has(Style.ILLUMINATE) || choose.has(Style.ILLUMINATE))) glow += 0.12f*strength;
        glow = Math.clamp(glow + wave*theme.ambient().pulse()*0.25f,0,1);
        int accent = state.color() < 0 ? rgb : mix(rgb,state.color(),win ? progress : 1);
        int edge = mix(accent,0xffffff,0.14f + glow*0.42f);
        float light = dim ? theme.state("disabled").light() : normal.light()+(1-normal.light())*strength;
        int base = mix(0,0xffffff,light);
        c.panel(sprite("card",state),0,0,w,h,base,opacity);
        c.sprite(sprite("trim",state),0,0,w,h,color(base,opacity));
        c.sprite(sprite("border",state),0,0,w,h,color(edge,opacity*(0.7f+0.3f*glow)));
        Sprite overlay = state.textures().getOrDefault("overlay",rarity.textures().get("overlay"));
        c.sprite(overlay,0,0,w,h,color(edge,opacity));
        if (animation.full && theme.ambient().highlight() > 0 && state.highlight() > 0) {
            float phase = ((now + slot*731L) % theme.ambient().period()) / (float)theme.ambient().period();
            int x = (int)(w*phase) - 6;
            float shine = theme.ambient().highlight() * (0.5f + glow);
            if (over.has(Style.HIGHLIGHT)) shine += hot*.3f;
            if (choose.has(Style.HIGHLIGHT)) shine += active*.3f;
            int tint = color(edge,opacity * state.highlight() * rarity.highlight() * shine);
            c.sprite("spark",x,-3,12,12,tint);
            c.sprite("spark",w-12-x,h-9,12,12,tint);
        }
        int halo = Math.round(frame * (1.35f + glow*0.35f));
        c.sprite(sprite("halo",state),(w-halo)/2,iconY-halo/2,halo,halo,color(accent,opacity*(0.32f+0.65f*glow)));
        c.sprite(sprite("frame",state),(w-frame)/2,iconY-frame/2,frame,frame,color(edge,opacity));
        float beat = animation.full && choose.has(Style.PULSE) ? active*wave*.035f : 0;
        int size = Math.round(iconSize * (1 + 0.04f*strength + beat + (win && animation.full ? 0.23f*progress : 0)));
        int iy = iconY + Math.round(wave * theme.ambient().bob());
        drawIcon(c,w/2f,iy,size,edge,opacity);
        int dividerWidth = Math.min(106,contentWidth);
        c.sprite(sprite("divider",state),(w-dividerWidth)/2,dividerY,dividerWidth,7,color(edge,opacity));
        for (int i = 0; i < labels.size(); i++) {
            Row row = labels.get(i);
            int space = Math.round(contentWidth - row.line.width()*row.line.scale());
            int shift = switch (theme.text().alignment()) { case CENTER -> 0; case LEFT -> -space/2; case RIGHT -> space/2; };
            c.line(row.line,w/2+shift,row.y,opacity);
        }
        if (particles && theme.ambient().particles() > 0 && rarity.particles() > 0) {
            int count = Math.min(12,(int)((2+glow*4)*rarity.particles()*state.particles()));
            c.sparks(count,now,2600,14,10,w-28,iconY+12,edge,opacity*.75f);
            if (transition.has(Style.DISSOLVE) && !win) c.sparks(16,now,700,6,4,w-12,h-8,edge,4*visible*(1-visible));
        }
        if (strength > 0 || win) {
            int tint = color(theme.color("focus"),opacity*(win ? 1 : strength));
            if (sprite("focus",state) != null) c.sprite(sprite("focus",state),0,0,w,h,tint);
            else c.outline(-1,-1,w+2,h+2,tint);
        }
        if (active > 0) {
            Sprite marker = sprite("marker",state);
            if (marker != null) c.sprite(marker,w/2-10,h-14,20,20,color(0xffffff,opacity*active));
            else c.g.text(c.font,"✓",w/2-3,h-11,color(0xffffff,opacity*active),true);
        }
        if (win && particles) {
            c.burst(w/2,iconY,theme.ambient().burst(),(animation.elapsed(now)-240)/760f,edge,opacity);
        }
        if (clipped) c.g.disableScissor();
        pose.popMatrix();
    }
}
