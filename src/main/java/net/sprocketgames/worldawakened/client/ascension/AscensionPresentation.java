package net.sprocketgames.worldawakened.client.ascension;

import static net.sprocketgames.worldawakened.client.ascension.AscensionCanvas.*;
import static net.sprocketgames.worldawakened.client.ascension.AscensionLayout.*;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.*;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;

/** Measured text and artwork for the current viewport, invalidated on resize or resource reload. */
final class AscensionPresentation {
    static final String PREFIX = "worldawakened.ascension.";
    final AscensionTheme theme;
    final AscensionLayout layout;
    final WorldAwakenedOpenAscensionOfferPayload offer;
    final Font font;
    final Line heading, title, complete, preview, warning, waiting;
    final Map<Integer, Line> controls = new HashMap<>();
    final Map<Integer, String> clippedLabels = new HashMap<>();
    final Map<Integer, RewardCard> cards = new HashMap<>();
    final AscensionAnimation.Channel enabled = new AscensionAnimation.Channel();
    private Line status, position;
    private RewardDetails details;
    private int page;
    private final boolean sample;

    AscensionPresentation(AscensionTheme theme, Font font, AscensionLayout layout, AscensionSession session) {
        this.theme = theme;
        this.font = font;
        this.layout = layout;
        offer = session.offer;
        sample = session.preview;
        int w = layout.width();
        int available = w - (sample ? 170 : 24);
        float size = layout.height() < 300 ? 1.27f : Math.min(theme.text().headingScale(),2);
        heading = label("heading",available,"heading",size);
        complete = label("complete",available,"heading",size);
        title = line(font,theme,offer.title(),w - (layout.pages()>1 ? 102 : 24),theme.color("title"),1.12f);
        preview = line(font,theme,I18n.get(PREFIX+"preview"),73,theme.color("focus"),1);
        warning = line(font,theme,I18n.get(PREFIX+"permanent"),w-12,theme.color("title"),1);
        waiting = label("waiting",w-20,"title",1);
        controls.put(CONFIRM,control(CONFIRM,"confirm"));
        controls.put(LATER,control(LATER,sample ? "back" : "later"));
        controls.put(DETAILS,control(DETAILS,"details"));
        controls.put(PREVIOUS,control(PREVIOUS,"prev"));
        controls.put(NEXT,control(NEXT,"next"));
        controls.put(REPLAY,control(REPLAY,"replay"));
        refresh(session);
    }

    void page(int page) {
        this.page = page;
        if (layout.pages()>1) {
            int first = page*layout.columns()+1, last = layout.end(page);
            String label = first==last ? translated("position",first,layout.count())
                    : translated("range",first,last,layout.count());
            position = line(font,theme,label,layout.width()-100,theme.color("heading"),1);
        }
        cards.clear();
        for (int i = layout.columns()*page; i < layout.end(page); i++) {
            cards.put(i,new RewardCard(font,theme,layout,offer.choices().get(i)));
        }
    }

    void refresh(AscensionSession session) {
        if (session.waiting()) status = waiting;
        else if (!session.failure().isEmpty()) status = line(font,theme,I18n.get(session.failure()),layout.width()-20,theme.color("negative"),1);
        else if (session.selected() >= 0) status = line(font,theme,I18n.get(PREFIX+"selection",
                offer.choices().get(session.selected()).name()),layout.width()-20,theme.color("title"),1);
        else status = warning;
    }

    String translated(String key,Object... args) {
        String id = theme.label(key);
        return I18n.get(I18n.exists(id) ? id : PREFIX+key,args);
    }

    private Line label(String key, int width, String color, float scale) {
        return line(font,theme,translated(key),width,theme.color(color),scale);
    }

    private Line control(int id, String key) {
        String text = translated(key);
        int width = layout.button(id).w()-14;
        if (font.width(styled(theme,text))>width) clippedLabels.put(id,text);
        else clippedLabels.remove(id);
        return line(font,theme,text,width,theme.color("button"),1);
    }

    void backdrop(AscensionCanvas c, long now, float alpha, boolean particles) {
        int w = layout.width(), h = layout.height();
        c.backdrop(w,h,now,alpha,particles,true,theme.ambient().darkness());
    }

    void header(AscensionCanvas c, long now, AscensionAnimation animation) {
        boolean won = animation.celebrating();
        float exit = won ? 1-animation.phase("exit",now,0) : 1;
        float swap = won ? Math.clamp(animation.phase("completion",now,0),0,1) : 0;
        float t = won ? 1 : animation.phase("heading",now,0);
        if (t > 0 && swap < .5f) {
            Motion motion = theme.motion("heading");
            float alpha = motion.alpha(t)*(1-2*swap)*exit;
            begin(c,motion,animation.full ? 1-t : 0,layout.headingY()+6);
            heading(c,heading,layout.headingY(),alpha);
            int titleY = position==null ? (layout.titleY()+layout.descriptionY())/2 : layout.titleY();
            c.line(title,layout.center(),titleY,alpha);
            if (position!=null) c.line(position,layout.center(),layout.descriptionY(),alpha);
            c.g.pose().popMatrix();
        }
        if (swap > .5f) {
            swap = (swap-.5f)*2;
            Motion motion = theme.motion("completion");
            begin(c,motion,animation.full ? 1-swap : 0,layout.headingY()+12);
            heading(c,complete,layout.headingY()+6,motion.alpha(swap)*exit);
            c.g.pose().popMatrix();
        }
        if (sample) c.line(preview,43,8,1);
    }

    private void begin(AscensionCanvas c, Motion motion, float offset, int y) {
        var pose = c.g.pose();
        pose.pushMatrix();
        pose.translate(layout.center()-motion.horizontal(offset),y-motion.vertical(offset));
        float factor = motion.zoom(offset);
        pose.scale(factor,factor);
        pose.translate(-layout.center(),-y);
    }

    private void heading(AscensionCanvas c, Line label, int y, float alpha) {
        int mid = layout.center();
        c.line(label,mid,y,alpha);
        int half = Math.round(label.width()*label.scale()/2)+8;
        int width = Math.min(theme.layout().ornament(), mid - half - (sample ? 84 : 6));
        if (width < 24) return;
        int h = Math.max(7,width/6);
        int top = y + Math.round((8*label.scale()-h)/2);
        c.sprite("heading",mid-half-width,top,width,h,color(0xffffff,alpha));
        c.sprite("heading",mid+half,top,width,h,color(0xffffff,alpha));
    }

    void footer(AscensionCanvas c, AscensionSession session, AscensionAnimation animation, long now,
            int focus, int pressed, boolean detail) {
        float t = animation.celebrating() ? 1-animation.phase("depart",now,0) : animation.phase("controls",now,0);
        Motion controlsMotion = theme.motion("controls");
        float alpha = t <= 0 ? 0 : controlsMotion.alpha(t);
        begin(c,controlsMotion,animation.full ? 1-t : 0,layout.footer()+layout.buttonHeight()/2);
        if (alpha > .01f && !detail) {
            c.line(status,layout.center(),layout.footer() - (layout.height()<300 ? 13 : 17),alpha);
            boolean confirmEnabled = session.selected()>=0 && !session.locked();
            float ready = enabled.value(now,confirmEnabled,theme.motion("hover"),!animation.full);
            button(c,CONFIRM,confirmEnabled ? focus : NONE,confirmEnabled ? pressed : NONE,ready,alpha);
            button(c,LATER,focus,pressed,1,alpha);
            button(c,DETAILS,focus,pressed,session.locked()?0:1,alpha);
        }
        c.g.pose().popMatrix();
        if (!detail && layout.pages() > 1 && !session.locked()) {
            button(c,PREVIOUS,focus,pressed,page>0 ? 1 : 0,alpha);
            button(c,NEXT,focus,pressed,page<layout.pages()-1 ? 1 : 0,alpha);
        }
        if (sample && !detail) button(c,REPLAY,focus,pressed,1,1);
    }

    private void button(AscensionCanvas c, int id, int focus, int pressed, float ready, float alpha) {
        Box b = layout.button(id);
        boolean over = focus == id && ready > 0;
        Treatment state = theme.state(pressed == id ? "pressed" : over ? "hovered" : "normal");
        Treatment disabled = theme.state("disabled");
        Sprite base = theme.textures().get("button");
        if (ready < 1) c.panel(disabled.textures().getOrDefault("button",base),b.x(),b.y(),b.w(),b.h(),
                mix(0,0xffffff,disabled.light()),alpha);
        if (ready > 0) c.panel(state.textures().getOrDefault("button",base),b.x(),b.y(),b.w(),b.h(),
                mix(0,0xffffff,state.light()),ready*alpha);
        if (over) {
            var artwork = state.textures().getOrDefault("button",base);
            JournalButtonGlow.draw(c,JournalButtonGlow.forButton(theme,artwork),b.x(),b.y(),b.w(),b.h(),
                    theme.color("focus"),alpha);
        }
        Line label = controls.get(id);
        int rgb = mix(disabled.buttonText() < 0 ? 0xa5a5a5 : disabled.buttonText(),
                state.buttonText() < 0 ? label.color() : state.buttonText(),ready);
        c.line(new Line(label.text(),label.width(),rgb,1),b.cx(),b.cy()-4,alpha);
    }

    void openDetails(int index) {
        details = new RewardDetails(font,theme,layout,offer,index,cards.get(index));
        controls.put(CONFIRM,control(CONFIRM,"back"));
        controls.put(LATER,control(LATER,"up"));
        controls.put(DETAILS,control(DETAILS,"down"));
    }

    void closeDetails() {
        details = null;
        controls.put(CONFIRM,control(CONFIRM,"confirm"));
        controls.put(LATER,control(LATER,sample ? "back" : "later"));
        controls.put(DETAILS,control(DETAILS,"details"));
    }

    int visibleRows() { return details.visibleRows(); }
    int maxScroll() { return details.maxScroll(); }

    void drawDetails(AscensionCanvas c, int scroll, int focus, int pressed) {
        details.draw(c,scroll);
        button(c,LATER,focus,pressed,scroll>0 ? 1 : 0,1);
        button(c,CONFIRM,focus,pressed,1,1);
        button(c,DETAILS,focus,pressed,scroll<maxScroll() ? 1 : 0,1);
        if (sample) c.line(preview,43,3,1);
    }
}
