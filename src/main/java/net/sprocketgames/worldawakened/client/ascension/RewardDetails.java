package net.sprocketgames.worldawakened.client.ascension;

import static net.sprocketgames.worldawakened.client.ascension.AscensionCanvas.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.sprocketgames.worldawakened.client.ascension.AscensionLayout.Box;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;

/** The card artwork forms a fixed header. Only the measured text below it scrolls. */
final class RewardDetails {
    private record Row(Line line, int center) {}
    private final RewardCard card;
    private final List<Row> rows = new ArrayList<>();
    private final Geometry geometry;

    record Geometry(Box panel, int frame, int pitch, int pinned, int visible, int maxScroll) {
        static int textWidth(AscensionLayout layout) {
            return Math.min(352,layout.width()-70);
        }

        static Geometry fit(AscensionLayout layout, int preferredFrame, int headingRows, int totalRows) {
            boolean compact = layout.height() < 300;
            int width = Math.min(428,layout.width()-18);
            int bottom = layout.footer() - (compact ? 8 : 12);
            int available = bottom - 14;
            int frame = Math.min(preferredFrame, Math.clamp((available-88)/3,32,64));
            int pitch = compact ? 14 : 16;
            int margins = 14 + frame + 12 + 16;
            int height = Math.min(available, margins + (totalRows+1)*pitch);
            int capacity = Math.max(2,(height-margins)/pitch);
            // Very long names must remain fully readable without crowding out the body.
            int pinned = headingRows <= 3 && capacity >= headingRows+3 ? headingRows : 0;
            var box = new Box(layout.center()-width/2,bottom-height,width,height);
            return new Geometry(box,frame,pitch,pinned,capacity-pinned,Math.max(0,totalRows-capacity));
        }

        int iconY() { return panel.y()+14+frame/2; }
        int insetY() { return panel.y()+14+frame+4; }
        int textY() { return insetY()+8; }
        int bodyY() { return textY()+pinned*pitch; }
    }

    RewardDetails(Font font, AscensionTheme theme, AscensionLayout layout,
            WorldAwakenedOpenAscensionOfferPayload offer, int index, RewardCard card) {
        this.card = card;
        var choice = offer.choices().get(index);
        int width = Geometry.textWidth(layout);
        int center = layout.center();
        float nameScale = Math.clamp(theme.text().nameScale(),1.15f,1.3f);
        append(font,theme,choice.nameText(),width,theme.color("name"),nameScale,center,false);
        append(font,theme,choice.rarityText(),width,mix(card.accent(),0xffffff,.38f),1,center,false);
        int headingRows = rows.size();
        if (!choice.effects().isEmpty()) {
            rows.add(DIVIDER);
            for (var effect : choice.effects()) {
                String key = effect.polarity() < 0 ? "negative" : effect.polarity() > 0 ? "positive" : "neutral";
                append(font,theme,effect.text(),width,theme.color(key),1,center,false);
            }
        }
        if (!choice.description().isBlank()) {
            if (!choice.effects().isEmpty()) rows.add(GAP);
            append(font,theme,choice.descriptionText(),width,theme.color("description"),1,center,true);
        }
        if (!choice.flavour().getString().isBlank()) {
            rows.add(GAP);
            append(font,theme,choice.flavour(),width,theme.color("flavour"),1,center,true);
        }
        if (!offer.title().isBlank() || !offer.description().isBlank()) {
            rows.add(DIVIDER);
            append(font,theme,offer.titleText(),width,theme.color("title"),1,center,false);
            append(font,theme,offer.descriptionText(),width,theme.color("narrative"),1,center,true);
        }
        geometry = Geometry.fit(layout,theme.layout().frame(),headingRows,rows.size());
    }

    private static final Row GAP = new Row(null,0);
    private static final Row DIVIDER = new Row(null,1);

    private void append(Font font, AscensionTheme theme, Component text, int width, int rgb, float scale,
            int center, boolean prose) {
        List<Line> lines = new ArrayList<>();
        RewardCard.wrap(lines,font,theme,text,width,rgb,scale);
        for (Line line : lines) {
            // Keep a stable reading edge for paragraphs. Short captions stay centred.
            int offset = prose && lines.size() > 2 ? (width - line.width())/2 : 0;
            rows.add(new Row(line,center + (font.isBidirectional() ? offset : -offset)));
        }
    }

    int visibleRows() { return geometry.visible(); }
    int maxScroll() { return geometry.maxScroll(); }

    void draw(AscensionCanvas c, int scroll) {
        Box b = geometry.panel();
        int right = b.x()+b.w(), bottom = b.y()+b.h();
        c.panel(c.theme.textures().get("card"),b.x(),b.y(),b.w(),b.h(),0xffffff,1);
        c.sprite("trim",b.x(),b.y(),b.w(),b.h(),0xffffffff);

        // Fade just the card artwork, then give every line a fully opaque background.
        int paper = c.contrast ? 0 : c.theme.color("background");
        c.g.fillGradient(b.x()+11,geometry.insetY()-20,right-11,geometry.insetY(),color(paper,0),color(paper,1));
        card.drawDetailIcon(c,geometry.iconY(),geometry.frame());
        c.g.fill(b.x()+11,geometry.insetY(),right-11,bottom-12,color(paper,1));
        for (int i=0; i<geometry.pinned(); i++) {
            drawRow(c,rows.get(i),geometry.textY()+i*geometry.pitch());
        }
        int start = geometry.pinned()+scroll;
        for (int i=0; i<visibleRows() && start+i<rows.size(); i++) {
            drawRow(c,rows.get(start+i),geometry.bodyY()+i*geometry.pitch());
        }
        if (maxScroll() > 0) {
            int height = visibleRows()*geometry.pitch()-4;
            int thumb = Math.max(9,height*visibleRows()/(visibleRows()+maxScroll()));
            int y = geometry.bodyY()+(height-thumb)*scroll/maxScroll();
            c.g.fill(right-19,geometry.bodyY(),right-17,geometry.bodyY()+height,color(card.accent(),.18f));
            c.g.fill(right-19,y,right-17,y+thumb,color(c.contrast ? 0xffffff : card.accent(),1));
        }
    }

    private void drawRow(AscensionCanvas c, Row row, int y) {
        if (row == DIVIDER) c.sprite("divider",c.center-53,y,106,7,color(card.accent(),.88f));
        else if (row != GAP) c.line(row.line(),row.center(),y,1);
    }
}
