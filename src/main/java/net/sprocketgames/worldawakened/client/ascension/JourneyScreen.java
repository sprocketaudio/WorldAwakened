package net.sprocketgames.worldawakened.client.ascension;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.network.ClaimInspection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.sprocketgames.worldawakened.network.JourneyPayload;
import org.lwjgl.glfw.GLFW;

/** The journal is a read-only projection. Claiming an offer always goes through the normal server flow. */
public final class JourneyScreen extends Screen {
    private static final String KEY = "worldawakened.journal.";
    private record Row(FormattedCharSequence text, int y, int color, boolean heading, Component hint, int claim) {}
    private final Column phases = new Column(), bonuses = new Column();
    private Column active = phases;
    private int selected = -1;
    private String requested;
    private int pending;

    void updatePending(int count) {
        if (pending==count) return;
        pending = count;
        if (!library) rebuildWidgets();
    }
    private final JourneyPayload payload;
    private final List<net.sprocketgames.worldawakened.network.NarrativeEntry> stories;
    private boolean library,field;
    private boolean unreadChapters, currentUnread;

    @Override public void removed() {
        currentUnread = false;
        super.removed();
    }

    void chaptersUpdated(boolean unread) {
        unreadChapters = unread;
    }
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
    static Component marked(AscensionTheme theme, Component name, boolean unread) {
        if (!unread) return name;
        return Component.empty()
                .append(Component.literal("[!] ").withStyle(style -> style.withColor(theme.color("journal_unread"))))
                .append(name);
    }

    private void openLibrary(boolean bestiary) {
        currentUnread=false;
        field=bestiary;library=true;page=0;rebuildWidgets();
    }
    private void sections() {
        var data=payload.sections();
        int width=data.bestiary() && data.recap()?(panelWidth-40)/2:panelWidth-32;
        if (data.recap()) addRenderableWidget(new Action(left+16,top+39,width,marked(theme, sectionName("recap"), unreadChapters),
                b->NarrativeClient.request("","recap",0)));
        if (data.bestiary()) {
            var label = marked(theme, sectionName("bestiary"),
                    discoveries.stream().anyMatch(entry -> entry.state().equals("new")));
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
            var label = field ? marked(theme, entry.name(), entry.state().equals("new"))
                    : Component.translatable(KEY+entry.state().toLowerCase(java.util.Locale.ROOT),entry.name());
            var row=addRenderableWidget(new Action(left+18,top+43+i*25,panelWidth-36,label,
                    b->NarrativeClient.request(entry.id(),field?"field":"manual",0)));
            row.active=entry.replay() || !entry.state().equals("COMPLETED");
        }
        addRenderableWidget(new Action(left+16,y,44,Component.literal("<"),b->{page--;rebuildWidgets();})).active=page>0;
        addRenderableWidget(new Action(left+66,y,panelWidth-132,Component.translatable("gui.back"),b->{library=false;rebuildWidgets();}));
        addRenderableWidget(new Action(left+panelWidth-60,y,44,Component.literal(">"),b->{page++;rebuildWidgets();})).active=(page+1)*perPage<stories.size();
    }
    private AscensionTheme theme;
    private int left, top, panelWidth, panelHeight, generation;

    public JourneyScreen(JourneyPayload payload) {
        super(payload.journalTitle().isBlank() ? Component.translatable(KEY + "title") : Component.literal(payload.journalTitle()));
        this.payload = payload;
        unreadChapters = payload.sections().unreadChapters();
        currentUnread = payload.sections().currentUnread();
        pending = payload.pending();
        stories=new ArrayList<>(payload.sections().stories());
        discoveries=new ArrayList<>(payload.sections().discoveries());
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
        if (library) { libraryButtons(buttonY);return; }
        sections();
        int available=panelWidth-32;
        if (!stories.isEmpty()) {
            int w=pending>0 ? available/3 : available/2;
            addRenderableWidget(new Action(left+16,buttonY,w,Component.translatable(KEY+"stories",storyCount()),
                    b->openLibrary(false)));
            if (pending>0) addRenderableWidget(new Action(left+22+w,buttonY,available-w-71,
                    Component.translatable(KEY+"open",pending),b->{
                        onClose();
                        if (minecraft.player!=null) minecraft.player.connection.sendCommand("wa ascension open");
                    })).highlight = true;
            addRenderableWidget(new Action(left+panelWidth-75,buttonY,59,Component.translatable("gui.done"),b->onClose()));
        } else if (pending>0) {
            int w = (panelWidth-40)*2/3;
            addRenderableWidget(new Action(left+16,buttonY,w,Component.translatable(KEY+"open",pending),button -> {
                onClose();
                if (minecraft.player != null) minecraft.player.connection.sendCommand("wa ascension open");
            })).highlight = true;
            addRenderableWidget(new Action(left+24+w,buttonY,panelWidth-40-w,Component.translatable("gui.done"),b -> onClose()));
        } else {
            addRenderableWidget(new Action(width/2-54,buttonY,108,Component.translatable("gui.done"),b -> onClose()));
        }
        buildRows();
    }

    private int start() { return top+43+menuHeight(); }
    private int visible() { return panelHeight-92-menuHeight(); }

    private void buildRows() {
        phases.reset(left+17);
        bonuses.reset(left+panelWidth/2+12);
        phases.heading("current");
        if (payload.current().isEmpty()) phases.empty();
        else {
            phases.add(payload.current().getFirst(),"title",null,-1);
            if (payload.current().size()>1) phases.add(payload.current().get(1),"description",null,-1);
        }
        phases.height += 8;
        phases.heading("claimed");
        if (payload.claimed().isEmpty()) phases.empty();
        for (int i=0;i<payload.claimed().size();i++) {
            var claim = payload.claimed().get(i);
            phases.add(claim.name().copy().withStyle(style -> style.withUnderlined(true)),
                    "title",Component.translatable(KEY+"inspect",claim.name()),i);
        }
        bonuses.heading("bonuses");
        if (payload.bonuses().isEmpty()) bonuses.empty();
        for (var bonus : payload.bonuses()) {
            bonuses.add(bonus.text(),"journal_bonus",bonus.hint(),-1);
        }
        phases.scroll(0);
        bonuses.scroll(0);
    }

    private final class Column {
        final List<Row> rows = new ArrayList<>();
        int x, w, offset, height;

        void reset(int x) {
            this.x = x;
            w = panelWidth/2-34;
            height = 0;
            rows.clear();
        }

        void heading(String id) {
            var label = id.equals("current") ? marked(theme, sectionName(id), currentUnread)
                    : Component.translatable(KEY+id);
            for (var line : font.split(label,w-13)) {
                rows.add(new Row(line,height,theme.color("heading"),true,null,-1));
                height += 12;
            }
            height += 4;
        }

        void empty() { add(Component.translatable(KEY+"none"),"description",null,-1); }

        void add(Component text,String color,Component hint,int claim) {
            if (text.getString().isBlank()) return;
            for (var line : font.split(text,w)) {
                rows.add(new Row(line,height,theme.color(color),false,hint,claim));
                height += 11;
            }
            height += 4;
        }

        void scroll(int delta) {
            offset = Math.clamp(offset+delta,0,Math.max(0,height-visible()));
        }

        Row hit(double mx,double my) {
            if (mx<x || mx>=x+w || my<start() || my>=start()+visible()) return null;
            double local = my-start()+offset;
            for (var row : rows) if (local>=row.y && local<row.y+11) return row;
            return null;
        }

        void draw(GuiGraphicsExtractor g, AscensionCanvas c,int mx,int my) {
            int start = start(), end = start+visible();
            Row hovered = hit(mx,my);
            g.enableScissor(x-2,start-1,x+w+1,end);
            for (Row row : rows) {
                int y = start+row.y-offset;
                if (y+10 < start || y>=end) continue;
                if (row.heading) c.sprite("spark",x,y-1,10,10,0xff000000|row.color);
                boolean focus = row.claim>=0 && (row.claim==selected || hovered!=null && hovered.claim==row.claim);
                if (focus) g.fill(x-1,y-1,x+w,y+10,0x44000000|theme.color("focus"));
                g.text(font,row.text,x+(row.heading ? 13 : 0),y,0xff000000|row.color,true);
            }
            g.disableScissor();
            if (hovered!=null && hovered.hint!=null && !hovered.hint.getString().isBlank()) {
                g.setTooltipForNextFrame(font,font.split(hovered.hint,Math.min(300,width-32)),mx,my);
            }
            if (height>visible()) {
                int h = Math.max(12,visible()*visible()/height);
                int y = start + (visible()-h)*offset/(height-visible());
                g.fill(x+w+4,start,x+w+6,end,0x45ffffff);
                g.fill(x+w+4,y,x+w+6,y+h,0xff000000|theme.color(active==this ? "focus" : "heading"));
            }
        }
    }

    private void request(int index) {
        requested = payload.claimed().get(index).key();
        ClientPacketDistributor.sendToServer(new ClaimInspection.Request(requested));
    }

    public void inspect(ClaimInspection response) {
        if (!library && response.key().equals(requested)) {
            requested = null;
            AscensionScreen.inspect(this,response.display());
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        selected = -1;
        if (!library && event.button()==0) {
            Row row = phases.hit(event.x(),event.y());
            if (row!=null && row.claim>=0) {
                request(row.claim);
                return true;
            }
        }
        return super.mouseClicked(event,twice);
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
        if (!library) {
            g.fill(width/2,start,width/2+1,end,0x55000000|theme.color("heading"));
            phases.draw(g,c,mx,my);
            bonuses.draw(g,c,mx,my);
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
        selected = -1;
        active = x<width/2 ? phases : bonuses;
        active.scroll(-(int)Math.round(dy*24));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (library && event.key()==GLFW.GLFW_KEY_ESCAPE) {library=false;rebuildWidgets();return true;}
        if (library) return super.keyPressed(event);
        switch (event.key()) {
            case GLFW.GLFW_KEY_LEFT -> active = phases;
            case GLFW.GLFW_KEY_RIGHT -> active = bonuses;
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_UP -> {
                int step = event.key()==GLFW.GLFW_KEY_DOWN ? 1 : -1;
                if (active==phases && !payload.claimed().isEmpty()) {
                    int next = selected<0 ? (step>0 ? 0 : -1) : selected+step;
                    for (var row : phases.rows) if (next>=0 && row.claim==next) {
                        if (row.y<=phases.offset+visible() || selected>=0) {
                            setFocused(null);
                            selected = next;
                            phases.scroll(row.y<phases.offset ? row.y-phases.offset :
                                    Math.max(0,row.y+11-phases.offset-visible()));
                            return true;
                        }
                        break;
                    }
                }
                active.scroll(step*14);
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> active.scroll(visible()-12);
            case GLFW.GLFW_KEY_PAGE_UP -> active.scroll(12-visible());
            case GLFW.GLFW_KEY_HOME -> active.scroll(-active.offset);
            case GLFW.GLFW_KEY_END -> active.scroll(active.height);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_KP_ENTER -> {
                if (selected<0) return super.keyPressed(event);
                request(selected);
                return true;
            }
            default -> { selected = -1; return super.keyPressed(event); }
        }
        selected = -1;
        return true;
    }

    private final class Action extends Button {
        private boolean highlight;
        Action(int x,int y,int w,Component label,OnPress action) {
            super(x,y,w,22,label,action,DEFAULT_NARRATION);
        }

        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick) {
            int mid = getX()+getWidth()/2;
            var c = new AscensionCanvas(g,theme,font,false,mid);
            int x=getX(), y=getY(), w=getWidth(), h=getHeight();
            boolean focus = active && isFocused();
            boolean hover = active && isHovered();
            boolean pendingGlow = highlight && pending>0;
            var sprite = theme.state(focus || hover ? "hovered" : active ? "normal" : "disabled").textures()
                    .getOrDefault("button",theme.textures().get("button"));
            c.panel(sprite,x,y,w,h,0xffffff,active ? 1 : .55f);
            var edge = JournalButtonGlow.forButton(theme,sprite);
            if (pendingGlow) {
                var reader = theme.reader();
                boolean motion = WorldAwakenedClientConfig.JOURNAL_PULSE.get()
                        && WorldAwakenedClientConfig.ASCENSION_MOTION.get()==WorldAwakenedClientConfig.Motion.FULL
                        && minecraft.options.screenEffectScale().get()>=.5;
                double phase = (System.nanoTime()/1_000_000L % reader.period())/(double)reader.period();
                float pulse = motion ? (float)(.83-.17*Math.cos(2*Math.PI*phase)) : .9f;
                int rgb = theme.color("journal_pending");
                JournalButtonGlow.draw(c,edge,x,y,w,h,rgb,pulse*reader.intensity());
                if (motion && edge!=null && reader.intensity()>0) {
                    int glint = x-16+(int)((w+32)*phase);
                    float strength = (float)Math.sin(Math.PI*phase)*reader.intensity()*.45f;
                    int shine = AscensionCanvas.mix(rgb,0xffffff,.6f);
                    for (int band=-2;band<=2;band++) {
                        int start = glint+band*4-2;
                        g.enableScissor(start,y-3,start+4,y+h+3);
                        JournalButtonGlow.draw(c,edge,x,y,w,h,shine,strength*(1-Math.abs(band)*.33f));
                        g.disableScissor();
                    }
                }
            }
            if (focus || hover) {
                int rgb = theme.color(focus ? "focus" : "heading");
                JournalButtonGlow.draw(c,edge,x,y,w,h,rgb,focus ? .9f : .48f);
            }
            if (isHoveredOrFocused() && font.width(getMessage())>getWidth()-12)
                g.setTooltipForNextFrame(font,font.split(getMessage(),Math.min(280,JourneyScreen.this.width-32)),mx,my);
            c.line(AscensionCanvas.styledLine(font, theme, getMessage(), getWidth() - 12, theme.color("title")),
                    mid, getY() + 7, 1);
        }
    }
}
