package net.sprocketgames.worldawakened.client.ascension;

import java.util.ArrayList;
import java.util.List;
import net.sprocketgames.worldawakened.client.ascension.AscensionCanvas.Line;

/** Paginate measured, styled text before drawing. Pages advance only in response to the player. */
final class OfferIntro {
    private final List<Line> lines = new ArrayList<>();
    private final Line hint;
    private final int titleLines, pitch, capacity, background, fade, center, height, right;
    private int page;

    OfferIntro(AscensionPresentation view) {
        var theme = view.theme;
        var reader = theme.reader();
        center = view.layout.center();
        height = view.layout.height();
        right = view.layout.width()-16;
        int width = Math.min(reader.width(),view.layout.width()-40);
        RewardCard.wrap(lines,view.font,theme,view.offer.titleText(),width,theme.color("title"),1.45f);
        titleLines = lines.size();
        RewardCard.wrap(lines,view.font,theme,view.offer.descriptionText(),width,theme.color("narrative"),reader.scale());
        hint = AscensionCanvas.line(view.font,theme,view.translated("continue"),view.layout.width()-32,theme.color("heading"),1);
        pitch = (int)Math.ceil(Math.max(1.45f,reader.scale())*12);
        capacity = Math.max(1,(height-76)/pitch);
        background = theme.motion("background").delay()+theme.motion("background").duration();
        fade = reader.fade();

    }

    void restorePage(OfferIntro previous) {
        page = Math.min((previous.page * previous.capacity) / capacity, Math.max(0,(lines.size()-1)/capacity));
    }

    boolean advance() {
        if ((page+1)*capacity>=lines.size()) return false;
        page++;
        return true;
    }

    void draw(AscensionCanvas canvas,long elapsed,boolean motion) {
        int first = page*capacity;
        int end = Math.min(lines.size(),first+capacity);
        long time = elapsed-background;
        boolean split = first<titleLines && titleLines<end;
        int y = (height-(end-first)*pitch)/2-(split ? 14 : 6);
        for (int i=first;i<end;i++) {
            if (split && i==titleLines) y+=14;
            long age = time-(split && i>=titleLines ? fade : 0);
            float alpha = !motion || page>0 ? 1 : fade==0 ? (age>=0 ? 1 : 0) : Math.clamp((float)age/fade,0,1);
            canvas.line(lines.get(i),center,y,alpha);
            y+=pitch;
        }
        canvas.line(hint,right-(int)Math.ceil(hint.width()*hint.scale()/2),height-22,1);
    }
}
