package net.sprocketgames.worldawakened.client.ascension;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.sprocketgames.worldawakened.network.JourneyPayload;
import org.lwjgl.glfw.GLFW;

/** The journal is a read-only projection. Claiming an offer always goes through the normal server flow. */
public final class JourneyScreen extends Screen {
    private static final String KEY = "worldawakened.journal.";
    private record Row(FormattedCharSequence text, int x, int y, int color, boolean heading) {}
    private final List<Row> rows = new ArrayList<>();
    private final JourneyPayload payload;
    private final List<net.sprocketgames.worldawakened.network.NarrativeEntry> stories;
    private boolean library,field;
    private final List<net.sprocketgames.worldawakened.network.NarrativeEntry> discoveries;
    private int menuHeight() {return !library && (payload.sections().recap() || payload.sections().bestiary())?28:0;}
    private Component sectionName(String id) {
        String key = theme.labels().getOrDefault(id, KEY + id);
        return Component.translatable(net.minecraft.client.resources.language.I18n.exists(key) ? key : KEY + id);
    }
    void fieldRead(String id) {
        discoveries.replaceAll(e->e.id().equals(id) ? new net.sprocketgames.worldawakened.network.NarrativeEntry(
                id,e.name(),"known",true) : e);
    }
    private void openLibrary(boolean bestiary) {
        field=bestiary;library=true;page=0;rebuildWidgets();
    }
    private void sections() {
        var data=payload.sections();
        int width=data.bestiary() && data.recap()?(panelWidth-40)/2:panelWidth-32;
        if (data.recap()) addRenderableWidget(new Action(left+16,top+39,width,sectionName("recap"),
                b->NarrativeClient.request("","recap",0)));
        if (data.bestiary()) {
            var label=sectionName("bestiary").copy();
            if (discoveries.stream().anyMatch(e->e.state().equals("new"))) label.append("  !");
            addRenderableWidget(new Action(left+panelWidth-width-16,top+39,width,label,b->openLibrary(true)));
        }
    }
    private int page;
    private int perPage;
    private int storyCount() { return (int)stories.stream().filter(e -> !e.state().equals("COMPLETED")).count(); }

    void storyRead(String id,boolean complete,boolean archive) {
        for (int i=0;i<stories.size();i++) {
            var entry=stories.get(i);
            if (!entry.id().equals(id)) continue;
            if (complete && !archive) stories.remove(i);
            else stories.set(i,new net.sprocketgames.worldawakened.network.NarrativeEntry(id,entry.name(),
                    complete?"COMPLETED":"VIEWED",entry.replay()));
            if (stories.isEmpty()) library=false;
            return;
        }
    }

    private void libraryButtons(int y) {
        var stories=field ? discoveries : this.stories;
        perPage=Math.max(1,(panelHeight-96)/25);
        page=Math.clamp(page,0,Math.max(0,(stories.size()-1)/perPage));
        for (int i=0;i<perPage && page*perPage+i<stories.size();i++) {
            var entry=stories.get(page*perPage+i);
            var label=Component.translatable(KEY+entry.state().toLowerCase(java.util.Locale.ROOT),entry.name());
            var row=addRenderableWidget(new Action(left+18,top+43+i*25,panelWidth-36,label,
                    b->NarrativeClient.request(entry.id(),field?"field":"manual",0)));
            row.active=entry.replay() || !entry.state().equals("COMPLETED");
        }
        addRenderableWidget(new Action(left+16,y,44,Component.literal("<"),b->{page--;rebuildWidgets();})).active=page>0;
        addRenderableWidget(new Action(left+66,y,panelWidth-132,Component.translatable("gui.back"),b->{library=false;rebuildWidgets();}));
        addRenderableWidget(new Action(left+panelWidth-60,y,44,Component.literal(">"),b->{page++;rebuildWidgets();})).active=(page+1)*perPage<stories.size();
    }
    private final java.util.Set<Integer> unread;
    private final List<Integer> markerRows = new ArrayList<>();
    private AscensionTheme theme;
    private int left, top, panelWidth, panelHeight, offset, maximum, generation;

    public JourneyScreen(JourneyPayload payload) {
        super(payload.journalTitle().isBlank() ? Component.translatable(KEY + "title") : Component.literal(payload.journalTitle()));
        this.payload = payload;
        stories=new ArrayList<>(payload.sections().stories());
        discoveries=new ArrayList<>(payload.sections().discoveries());
        unread = java.util.Set.copyOf(payload.unread());
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {}

    @Override protected void init() {
        generation = AscensionThemes.generation();
        theme = AscensionThemes.resolve("", payload.theme());
        panelWidth = Math.min(464,width-16);
        panelHeight = Math.min(336,height-14);
        top = (height-panelHeight)/2;
        left = (width-panelWidth)/2;
        int buttonY = top + panelHeight - 34;
        if (library) { rows.clear();markerRows.clear();maximum=0;libraryButtons(buttonY);return; }
        sections();
        int available=panelWidth-32;
        if (!stories.isEmpty()) {
            int w=payload.pending()>0 ? available/3 : available/2;
            addRenderableWidget(new Action(left+16,buttonY,w,Component.translatable(KEY+"stories",storyCount()),
                    b->openLibrary(false)));
            if (payload.pending()>0) addRenderableWidget(new Action(left+22+w,buttonY,available-w-71,
                    Component.translatable(KEY+"open",payload.pending()),b->{
                        onClose();
                        if (minecraft.player!=null) minecraft.player.connection.sendCommand("wa ascension open");
                    }));
            addRenderableWidget(new Action(left+panelWidth-75,buttonY,59,Component.translatable("gui.done"),b->onClose()));
        } else if (payload.pending()>0) {
            int w = (panelWidth-40)*2/3;
            addRenderableWidget(new Action(left+16,buttonY,w,Component.translatable(KEY+"open",payload.pending()),button -> {
                onClose();
                if (minecraft.player != null) minecraft.player.connection.sendCommand("wa ascension open");
            }));
            addRenderableWidget(new Action(left+24+w,buttonY,panelWidth-40-w,Component.translatable("gui.done"),b -> onClose()));
        } else {
            addRenderableWidget(new Action(width/2-54,buttonY,108,Component.translatable("gui.done"),b -> onClose()));
        }
        buildRows();
    }

    private void buildRows() {
        rows.clear();
        markerRows.clear();
        boolean split = panelWidth >= 365;
        int x = left+21, w = (split ? panelWidth/2 : panelWidth)-42;
        int y = section("current",x,0,w);
        if (payload.current().isEmpty()) y = paragraph(Component.translatable(KEY+"none"),x,y,w,"description");
        for (int i=0;i<payload.current().size();i++) {
            if (unread.contains(i)) markerRows.add(y);
            y = paragraph(payload.current().get(i),x,y,w,i%2==0?"title":"description");
        }
        y = entries("history",payload.history(),x,y+8,w,"description");
        int right = split ? x+panelWidth/2 : x;
        int next = entries("claimed",payload.claimed(),right,split ? 0 : y+8,w,"title");
        next = entries("bonuses",payload.bonuses(),right,next+8,w,"positive");
        maximum = Math.max(0,Math.max(y,next) - (panelHeight-92-menuHeight()));
        offset = Math.clamp(offset,0,maximum);
    }

    private int entries(String id,List<Component> values,int x,int y,int w,String color) {
        y = section(id,x,y,w);
        if (values.isEmpty()) return paragraph(Component.translatable(KEY+"none"),x,y,w,"description");
        for (int i=0; i<values.size(); i++) {
            var value = values.get(i);
            if (id.equals("history") && unread.contains(-1-i)) markerRows.add(y);
            y = paragraph(value,x,y,w,value.getString().startsWith("-") ? "negative" : color);
        }
        return y;
    }

    private int section(String key,int x,int y,int w) {
        var label = Component.translatable(KEY+key);
        for (var line : font.split(label,w-13)) {
            rows.add(new Row(line,x+13,y,theme.color("heading"),true));
            y += 12;
        }
        return y+4;
    }

    private int paragraph(Component text,int x,int y,int w,String color) {
        if (text.getString().isBlank()) return y;
        for (var line : font.split(text,w)) {
            rows.add(new Row(line,x,y,theme.color(color),false));
            y += 11;
        }
        return y+3;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
        if (generation != AscensionThemes.generation()) rebuildWidgets();
        var c = new AscensionCanvas(g,theme,font,minecraft.options.highContrast().get(),width/2);
        g.fill(0,0,width,height,0xad030811);
        int right = left + panelWidth, bottom = top + panelHeight;
        g.fill(left+4,top+4,right-4,bottom-4,0xfa000000|theme.color("background"));
        c.sprite("border",left,top,panelWidth,panelHeight,-1);
        c.line(AscensionCanvas.line(font,theme,library ? (field ? sectionName("bestiary").getString()+"   "+(page+1)+" / "+(1+(discoveries.size()-1)/perPage) : Component.translatable(KEY+"archive",page+1,1+(stories.size()-1)/perPage).getString()) : title.getString(),panelWidth-52,theme.color("title"),1.35f),width/2,top+13,1);
        c.sprite("divider",left+22,top+29,panelWidth-44,6,-1);
        if (library && field && discoveries.isEmpty())
            c.line(AscensionCanvas.line(font,theme,Component.translatable(KEY+"empty_field").getString(),panelWidth-40,
                    theme.color("description"),1),width/2,top+panelHeight/2,1);
        int start = top+43+menuHeight(), end = bottom-49;
        if (!library && panelWidth>=365) g.fill(width/2,start,width/2+1,end,0x55000000|theme.color("heading"));
        g.enableScissor(left+8,start-1,right-9,end);
        for (Row row : rows) {
            int y = start+row.y()-offset;
            if (y+10 < start || y>=end) continue;
            if (row.heading()) c.sprite("spark",row.x()-14,y-1,10,10,0xff000000|row.color());
            g.text(font,row.text(),row.x(),y,0xff000000|row.color(),true);
        }
        for (int row : markerRows)
            JournalIndicator.badge(g,c,theme,left+10,start+row-offset,false);
        g.disableScissor();
        if (maximum>0) {
            int h = Math.max(12,(end-start)*(end-start)/(end-start+maximum));
            int y = start + (end-start-h)*offset/maximum;
            g.fill(right-14,start,right-12,end,0x45ffffff);
            g.fill(right-14,y,right-12,y+h,0xff000000|theme.color("heading"));
        }
        var info = ProgressHud.eventSummary();
        if (!info.getString().isEmpty()) {
            c.line(AscensionCanvas.line(font,theme,info.getString(),panelWidth-32,theme.color("heading"),1),width/2,end+2,1);
        }
        super.extractRenderState(g,mx,my,tick);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (library) {
            page=Math.clamp(page-(int)Math.signum(dy),0,Math.max(0,((field?discoveries:stories).size()-1)/perPage));
            rebuildWidgets();return true;
        }
        offset = Math.clamp(offset-(int)Math.round(dy*24),0,maximum);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (library && event.key()==GLFW.GLFW_KEY_ESCAPE) {library=false;rebuildWidgets();return true;}
        if (library) return super.keyPressed(event);
        switch (event.key()) {
            case GLFW.GLFW_KEY_DOWN -> offset = Math.min(maximum,offset+14);
            case GLFW.GLFW_KEY_UP -> offset = Math.max(0,offset-14);
            case GLFW.GLFW_KEY_PAGE_DOWN -> offset = Math.min(maximum,offset+panelHeight-104);
            case GLFW.GLFW_KEY_PAGE_UP -> offset = Math.max(0,offset-panelHeight+104);
            case GLFW.GLFW_KEY_HOME -> offset = 0;
            case GLFW.GLFW_KEY_END -> offset = maximum;
            default -> { return super.keyPressed(event); }
        }
        return true;
    }

    private final class Action extends Button {
        Action(int x,int y,int w,Component label,OnPress action) {
            super(x,y,w,22,label,action,DEFAULT_NARRATION);
        }

        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick) {
            int mid = getX()+getWidth()/2;
            var c = new AscensionCanvas(g,theme,font,false,mid);
            c.sprite("button",getX(),getY(),getWidth(),getHeight(),-1);
            if (isHoveredOrFocused()) c.outline(getX()-1,getY()-1,getWidth()+2,getHeight()+2,0xff000000|theme.color("heading"));
            c.line(AscensionCanvas.line(font,theme,getMessage().getString(),getWidth()-12,theme.color("title"),1),mid,getY()+7,1);
        }
    }
}
