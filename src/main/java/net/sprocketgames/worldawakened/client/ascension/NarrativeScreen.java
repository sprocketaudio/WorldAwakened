package net.sprocketgames.worldawakened.client.ascension;

import static net.sprocketgames.worldawakened.client.ascension.AscensionCanvas.color;
import static net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig.*;
import static org.lwjgl.glfw.GLFW.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;
import net.sprocketgames.worldawakened.narrative.NarrativeDefinition;

/** Pure presentation. Finishing a live session acknowledges a delivery, never an action. */
public final class NarrativeScreen extends Screen {
    private record Row(FormattedCharSequence glyphs,int width,int y,float scale,int rgb,long start,int speed,int fade) {}
    private record Cue(long time,String sound) {}
    private final Screen parent;
    private final NarrativeDefinition story;
    private final String global,mode;
    private final long token;
    private final List<Row> rows=new ArrayList<>();
    private final List<Cue> cues=new ArrayList<>();
    private AscensionTheme theme;
    private AscensionAudio audio;
    private AscensionTheme.Sprite image;
    private ImageSize imageSize;

    record ImageSize(int width,int height) {
        static ImageSize fit(int sourceWidth,int sourceHeight,int requested,int widthLimit,int heightLimit) {
            double scale = Math.min((double)requested/Math.max(sourceWidth,sourceHeight),
                    Math.min((double)widthLimit/sourceWidth,(double)heightLimit/sourceHeight));
            return new ImageSize(Math.max(1,(int)(sourceWidth*scale)),Math.max(1,(int)(sourceHeight*scale)));
        }
    }

    private AscensionTheme.Sprite loadImage(Identifier id) {
        var resource = minecraft.getResourceManager().getResource(id);
        if (resource.isPresent()) {
            // The PNG header gives the aspect ratio without decoding the texture.
            try (var stream = new java.io.DataInputStream(resource.get().open())) {
                if (stream.readLong()==0x89504E470D0A1A0AL && stream.readInt()==13 && stream.readInt()==0x49484452) {
                    int width = stream.readInt(), height = stream.readInt();
                    if (width>0 && height>0) return new AscensionTheme.Sprite(id,width,height,0);
                }
            } catch (java.io.IOException ignored) {
                // An unreadable resource uses the same fallback as a missing image.
            }
        }
        AscensionThemes.warnMissing(id.toString());
        return theme.textures().get("fallback");
    }
    private NarrativeDefinition.Page page;
    private int index,scroll,maxScroll,content,w,h,left,top,generation,cue,fade;
    private long started,finish,exit;
    private boolean skipped,instant,full;
    private Button action;
    private RecapPages sheets;
    private int sheet, bodyStart, savedSheet, savedChapter = 1, savedChapterSheet;
    private boolean prose, contents;
    private int unreadChapters, firstRow, rowCount;
    private long chapterToken;
    private Button chapterButton;

    static int firstUnread(int mask) {
        return mask == 0 ? 1 : Integer.numberOfTrailingZeros(mask) + 1;
    }

    void chapterState(long receipt, int unread) {
        chapterToken = receipt;
        unreadChapters = unread;
        savedChapter = firstUnread(unread);
        if (parent instanceof JourneyScreen journal) journal.chaptersUpdated(unread != 0);
    }

    private Component chaptersLabel() {
        return JourneyScreen.marked(theme, Component.translatable("worldawakened.story.chapters"), unreadChapters != 0);
    }

    private void chapterDisplayed() {
        if (!book() || index == 0 || chapterToken == 0 || sheet + 1 != sheets.count()) return;
        int bit = 1 << (index - 1);
        if ((unreadChapters & bit) == 0) return;
        unreadChapters &= ~bit;
        NarrativeClient.request(Integer.toString(index), "chapter_read", chapterToken);
        if (parent instanceof JourneyScreen journal) journal.chaptersUpdated(unreadChapters != 0);
        chapterButton.setMessage(chaptersLabel());
    }
    private boolean recap() { return mode.equals("recap"); }
    private boolean book() { return recap() && story.pages().size() > 1; }
    private static long now() { return System.nanoTime()/1_000_000; }

    NarrativeScreen(Screen parent,NarrativeDefinition story,String global,String mode,long token) {
        super(story.name());
        this.parent=parent;this.story=story;this.global=global;this.mode=mode;this.token=token;
    }

    public static void preview(Screen parent,NarrativeDefinition story,String global) {
        net.minecraft.client.Minecraft.getInstance().setScreen(new NarrativeScreen(parent,story,global,"preview",0));
    }

    public static void previewEntry(Screen parent,NarrativeDefinition story,String global) {
        net.minecraft.client.Minecraft.getInstance().setScreen(new NarrativeScreen(parent,story,global,"recap",0));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {}
    private boolean last() { return index==story.pages().size()-1; }
    private boolean ready() { return skipped || now()-started>=finish; }
    private Component label() {
        if (recap()) return story.dismiss();
        if (!ready()) return Component.translatable("worldawakened.story.reveal");
        return last() ? story.dismiss() : Component.translatable("worldawakened.story.next");
    }

    @Override protected void init() {
        theme=AscensionThemes.resolve(story.theme(),global);
        generation=AscensionThemes.generation();
        audio=new AscensionAudio(theme);
        page=story.pages().get(index);
        if (contents) {
            chapterIndex();
            return;
        }
        instant=mode.equals("recap") || mode.equals("field") || ASCENSION_MOTION.get()==Motion.OFF;
        full=!instant && ASCENSION_MOTION.get()==Motion.FULL;
        fade=instant ? 0 : Math.min(page.fade(),full ? 3000 : 150);
        rows.clear();cues.clear();image=null;
        prose = recap() && (index > 0 || page.lines().size() > 1 ||
                page.lines().stream().anyMatch(l -> font.width(l.text()) > 1200));
        w=Math.min(width-28,prose || !page.image().isEmpty() && page.imageSize()>40 ? 620 : 430);
        content=0;
        if (!page.image().isEmpty()) {
            image = loadImage(Identifier.parse(page.image()));
            if (image!=null) {
                boolean hasText = !page.title().getString().isBlank() || !page.subtitle().getString().isBlank()
                        || !page.speaker().getString().isBlank() || !page.lines().isEmpty();
                int textReserve = hasText ? 48 : 0;
                imageSize = ImageSize.fit(image.width(),image.height(),page.imageSize(),w-48,
                        Math.max(1,height-106-textReserve));
                content += imageSize.height()+8;
            }
        }
        long time=fade;
        cues.add(new Cue(0,page.sound()));
        add(page.speaker(),1,"description",0,0,fade);
        add(page.title(),Math.clamp(theme.text().headingScale(),1.2f,1.65f),"heading",0,0,fade);
        add(page.subtitle(),1,"description",0,0,fade);
        if (content>0 && !page.lines().isEmpty()) content+=7;
        bodyStart=content;
        for (var line:page.lines()) {
            if (!instant) time+=line.delay();
            cues.add(new Cue(time,line.sound()));
            int speed=full && line.reveal().equals("typewriter") ? line.speed() : 0;
            int reveal=instant || speed!=0 || line.reveal().equals("instant") ? 0 : 280;
            if (line.emphasis()) content+=6;
            time+=add(line.text(),line.emphasis()?1.35f:1,line.emphasis()?"title":"description",time,speed,reveal);
        }
        finish=instant ? 0 : Math.max(time,page.pulses().isEmpty()?0:page.pulses().getLast()+350);
        h=Math.min(height-24,Math.max(prose ? Math.min(250,height-24) : 145,content+82));
        left=(width-w)/2;top=(height-h)/2;
        maxScroll=Math.max(0,content-(h-82));
        scroll=Math.min(scroll,maxScroll);
        if (started==0) started=now();
        if (recap()) {
            sheets = new RecapPages(h-82);
            for (var row : rows) sheets.row(row.y(), Math.round(12*row.scale()));
            sheet = Math.clamp(sheet, 0, sheets.count()-1);
            scroll = sheets.start(sheet);
            maxScroll = 0;
            if (book() || sheets.count() > 1) {
                readingControls();
                return;
            }
        }
        int bw=Math.min(w-48,184);
        action=control(width/2-bw/2,bw,label(),this::advance);
    }

    private void readingControls() {
        int available = Math.min(w-28, 416);
        int x = (width-available)/2;
        boolean arrows = index>0 || sheets.count()>1;
        int arrow = Math.clamp(available/12, 21, 35);
        int gap = 4;
        int inset = arrows ? arrow+gap : 0;
        int middle = available-2*inset;
        if (arrows) control(x,arrow,Component.literal("<"),()->turn(-1)).active = sheet>0 || index>1;
        int doneWidth = book() ? middle/5 : middle;
        if (book()) {
            var label = Component.translatable(index==0 ? "worldawakened.story.full" : "worldawakened.story.quick");
            int half = (middle-doneWidth-2*gap)/2;
            control(x+inset,half,label,this::toggleBook);
            chapterButton=control(x+inset+half+gap,half,chaptersLabel(),()-> {
                contents=true;
                firstRow=Math.max(0,(index==0 ? firstUnread(unreadChapters) : index)-1);
                rebuildWidgets();
            });
        }
        action=control(x+inset+middle-doneWidth,doneWidth,story.dismiss(),this::onClose);
        if (arrows) control(x+available-arrow,arrow,Component.literal(">"),()->turn(1)).active =
                sheet+1<sheets.count() || (index>0 && !last());
    }

    private void chapterIndex() {
        int count=story.pages().size()-1;
        rowCount=Math.clamp((height-112)/25,1,count);
        firstRow=Math.clamp(firstRow,0,count-rowCount);
        w=Math.min(width-28,430);
        h=88+rowCount*25;
        left=(width-w)/2;
        top=(height-h)/2;
        for (int i=0;i<rowCount;i++) {
            int chapter=firstRow+i+1;
            var name=story.pages().get(chapter).title();
            if (name.getString().isBlank()) name=Component.translatable("worldawakened.story.untitled",chapter);
            var label=JourneyScreen.marked(theme,name,(unreadChapters & (1 << (chapter-1)))!=0);
            var row=control(left+18,w-36,label,()-> {
                if (index==0) savedSheet=sheet;
                contents=false;
                index=chapter;
                sheet=0;
                rebuildWidgets();
            });
            row.setY(top+40+i*25);
        }
        boolean overflow=count>rowCount;
        int backWidth=overflow ? w-132 : Math.min(w-36,156);
        if (overflow) {
            control(left+18,42,Component.literal("<"),()->scrollIndex(-rowCount)).active=firstRow>0;
            control(left+w-60,42,Component.literal(">"),()->scrollIndex(rowCount)).active=firstRow+rowCount<count;
        }
        action=control((width-backWidth)/2,backWidth,Component.translatable("gui.back"),this::onClose);
    }

    private void scrollIndex(int delta) {
        int next=Math.clamp(firstRow+delta,0,story.pages().size()-1-rowCount);
        if (next!=firstRow) {
            firstRow=next;
            rebuildWidgets();
        }
    }

    private void toggleBook() {
        if (!book()) return;
        if (index==0) {
            savedSheet=sheet;
            index=savedChapter;
            sheet=savedChapterSheet;
        } else {
            savedChapter=index;
            savedChapterSheet=sheet;
            index=0;
            sheet=savedSheet;
        }
        rebuildWidgets();
    }

    private void turn(int delta) {
        int target = sheet+delta;
        if (target>=0 && target<sheets.count()) {
            sheet=target;
            scroll=sheets.start(sheet);
            clearWidgets();
            readingControls();
            return;
        }
        if (index>0 && delta>0 && !last()) { index++; sheet=0; }
        else if (index>1 && delta<0) { index--; sheet=Integer.MAX_VALUE; }
        else return;
        rebuildWidgets();
    }

    private Button control(int x,int bw,Component caption,Runnable press) {
        return addRenderableWidget(new Button(x,top+h-36,bw,21,caption,b->press.run(),supplier->supplier.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick) {
                var canvas=new AscensionCanvas(g,theme,font,minecraft.options.highContrast().get(),getX()+getWidth()/2);
                float opacity=!active?.35f:ready()?1:.72f;
                canvas.panel(theme.textures().get("button"),getX(),getY(),getWidth(),getHeight(),0xffffff,opacity);
                if (active && isHoveredOrFocused()) {
                    JournalButtonGlow.draw(canvas,JournalButtonGlow.forTheme(theme),getX(),getY(),getWidth(),getHeight(),
                            theme.color(isFocused() ? "focus" : "heading"),opacity*(isFocused() ? .9f : .55f));
                }
                if (isHoveredOrFocused() && font.width(getMessage())>getWidth()-14)
                    g.setTooltipForNextFrame(font,font.split(getMessage(),Math.min(280,NarrativeScreen.this.width-32)),mx,my);
                canvas.line(AscensionCanvas.styledLine(font,theme,getMessage(),getWidth()-14,theme.color("title")),getX()+getWidth()/2,getY()+7,1);
            }
        });
    }

    private long add(Component text,float scale,String color,long time,int speed,int fadeTime) {
        if (text.getString().isBlank()) return 0;
        var styled=text.copy().withStyle(style->style.withFont(theme.text().font()));
        long elapsed=0;
        for (var line:font.split(styled,(int)((w-50)/scale))) {
            rows.add(new Row(line,font.width(line),content,scale,theme.color(color),time+elapsed,speed,fadeTime));
            int[] count={0};
            line.accept((i,s,c)->{count[0]++;return true;});
            elapsed+=(long)count[0]*speed;
            content+=Math.round(12*scale);
        }
        content+=6;
        return elapsed+fadeTime;
    }

    private void play(String sound) {
        if (sound.isEmpty() || !ASCENSION_SOUNDS.get()) return;
        if (!sound.contains(":")) {audio.play(sound,now());return;}
        var event=SoundEvent.createVariableRangeEvent(Identifier.parse(sound));
        if (minecraft.getSoundManager().getSoundEvent(event.location())!=null)
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event,1,.5f));
    }

    private void advance() {
        if (recap()) { onClose(); return; }
        if (exit!=0) return;
        if (!ready()) {skipped=true;cue=cues.size();return;}
        exit=now();
    }

    private void restart(int pageNumber) {
        index=pageNumber;started=exit=0;skipped=false;cue=scroll=0;
        rebuildWidgets();
    }

    private void close(boolean complete) {
        if (token!=0) {
            if (complete) NarrativeClient.request(story.id().toString(),"complete",token);
            if (parent instanceof JourneyScreen journal) journal.storyRead(story.id().toString(),complete,story.archive());
        }
        minecraft.setScreen(parent);
    }

    @Override public void onClose() {
        if (contents) { contents=false; rebuildWidgets(); return; }
        close(false);
    }

    @Override public void tick() {
        if (minecraft.player==null || !minecraft.player.isAlive() || minecraft.player.hurtTime>0
                || (mode.equals("auto") && NarrativeClient.danger())) {minecraft.setScreen(null);return;}
        if (generation!=AscensionThemes.generation()) rebuildWidgets();
        long elapsed=now()-started;
        while (cue<cues.size() && cues.get(cue).time()<=elapsed) {
            var sound=cues.get(cue++);
            if (!instant || cue==1) play(sound.sound());
        }
        if (exit!=0 && now()-exit>=Math.min(fade,300)) {
            if (last()) close(true); else restart(index+1);
            return;
        }
        if (!last() && !instant && !skipped && maxScroll==0 && page.advance()>0 && elapsed>=finish+page.advance()) advance();
        if (!contents && !action.getMessage().equals(label())) action.setMessage(label());
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (contents) {
            switch (e.key()) {
                case GLFW_KEY_PAGE_UP -> scrollIndex(-rowCount);
                case GLFW_KEY_PAGE_DOWN -> scrollIndex(rowCount);
                case GLFW_KEY_HOME -> scrollIndex(-15);
                case GLFW_KEY_END -> scrollIndex(15);
                default -> { return super.keyPressed(e); }
            }
            return true;
        }
        if (recap()) {
            switch (e.key()) {
                case GLFW_KEY_LEFT,GLFW_KEY_UP,GLFW_KEY_PAGE_UP -> turn(-1);
                case GLFW_KEY_RIGHT,GLFW_KEY_DOWN,GLFW_KEY_PAGE_DOWN -> turn(1);
                case GLFW_KEY_HOME -> { sheet=0; rebuildWidgets(); }
                case GLFW_KEY_END -> { sheet=sheets.count()-1; rebuildWidgets(); }
                default -> { return super.keyPressed(e); }
            }
            return true;
        }
        switch(e.key()) {
            case GLFW_KEY_SPACE,GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER,GLFW_KEY_RIGHT -> advance();
            case GLFW_KEY_R -> restart(0);
            case GLFW_KEY_LEFT -> restart(Math.max(0,index-1));
            case GLFW_KEY_DOWN -> scroll=Math.min(maxScroll,scroll+16);
            case GLFW_KEY_UP -> scroll=Math.max(0,scroll-16);
            case GLFW_KEY_PAGE_DOWN -> scroll=Math.min(maxScroll,scroll+h-88);
            case GLFW_KEY_PAGE_UP -> scroll=Math.max(0,scroll-h+88);
            case GLFW_KEY_HOME -> scroll=0;
            case GLFW_KEY_END -> scroll=maxScroll;
            default -> {return super.keyPressed(e);}
        }
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (contents && dy!=0) { scrollIndex(dy<0?1:-1); return true; }
        if (recap() && dy!=0) { turn(dy<0?1:-1); return true; }
        scroll=Math.clamp(scroll-(int)(dy*20),0,maxScroll);return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if (super.mouseClicked(e,twice)) return true;
        if (e.button()==0 && !ready()) {advance();return true;}
        return false;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        long time=now()-started;
        float enter=fade==0 || skipped ? 1:AscensionTheme.Easing.OUT.apply(time/(float)fade);
        float leave=exit==0 ? 0:AscensionTheme.Easing.IN_OUT.apply((now()-exit)/(float)Math.max(1,Math.min(fade,300)));
        float opacity=enter*(1-leave);
        var c=new AscensionCanvas(g,theme,font,minecraft.options.highContrast().get(),width/2);
        c.backdrop(width,height,time,(index==0?enter:1)*(last()?1-leave:1),full && ASCENSION_PARTICLES.get() && page.particles(),
                page.artwork(),page.dim()/100f);
        if (contents) {
            g.fill(left+4,top+4,left+w-4,top+h-4,color(theme.color("background"),.97f));
            c.sprite("border",left,top,w,h,color(0xffffff,1));
            c.line(AscensionCanvas.line(font,theme,Component.translatable("worldawakened.story.chapters").getString(),
                    w-40,theme.color("heading"),1.35f),width/2,top+13,1);
            c.sprite("divider",left+20,top+28,w-40,6,color(0xffffff,1));
            super.extractRenderState(g,mx,my,partial);
            return;
        }
        int y=top+(full ? Math.round((1-enter-leave)*12):0);
        if (page.panel()) {
            g.fill(left+4,y+4,left+w-4,y+h-4,color(theme.color("background"),opacity*.97f));
            c.sprite("border",left,y,w,h,color(0xffffff,opacity));
        }
        int accent=theme.color("heading");
        if (recap() && (index>0 || sheets.count()>1)) {
            String position=index>0 ? Component.translatable("worldawakened.story.chapter",index,story.pages().size()-1).getString() : "";
            if (sheets.count()>1) position+=(index>0?"   /   ":"")+Component.translatable("worldawakened.story.page",sheet+1,sheets.count()).getString();
            var marker=AscensionCanvas.line(font,theme,position,w-66,accent,1);
            int edge=Math.max(0,(w-marker.width())/2-32);
            g.fill(left+20,y+h-50,left+20+edge,y+h-49,color(accent,.5f));
            g.fill(left+w-20-edge,y+h-50,left+w-20,y+h-49,color(accent,.5f));
            c.line(marker,width/2,y+h-54,1);
        } else if (page.pulses().isEmpty()) c.sprite("divider",left+20,y+h-53,w-40,6,color(0xffffff,opacity));
        if (!page.pulses().isEmpty()) {
            int n=page.pulses().size(),step=Math.min(16,(w-64)/n);
            for (int i=0;i<n;i++) {
                long age=time-page.pulses().get(i);
                float brightness=instant || skipped ? .8f : age<0 ? .13f : .66f+(full?.34f:0)*Math.max(0,1-age/400f);
                int x=width/2+(2*i-n+1)*step/2;
                g.fill(x-3,y+h-52,x+3,y+h-48,color(accent,brightness*opacity));
                if (full && !skipped && age>=0 && age<450) c.sprite("spark",x-8,y+h-58,16,16,color(accent,(1-age/450f)*opacity));
            }
        }
        int start=y+21,span=h-82;
        int origin=start+Math.max(0,(span-content)/2)-scroll;
        g.enableScissor(left+8,start,left+w-8,start+span);
        if (image!=null && (!recap() || sheet==0)) {
            c.sprite(image,width/2-imageSize.width()/2,origin,imageSize.width(),imageSize.height(),color(0xffffff,opacity));
        }
        for (var row:rows) {
            if (recap() && row.y()>=sheets.end(sheet)) break;
            if (recap() && row.y()<scroll) continue;
            int ry=origin+row.y();
            if (ry<start-22 || ry>=start+span) continue;
            long age=time-row.start();
            if (age<0 && !skipped) continue;
            float alpha=opacity*(skipped || row.fade()==0?1:Math.clamp(age/(float)row.fade(),0,1));
            FormattedCharSequence text=row.glyphs();
            if (!skipped && row.speed()>0) {
                int[] leftGlyphs={(int)(age/row.speed())};
                text=sink->row.glyphs().accept((i,style,cp)->leftGlyphs[0]-->0 && sink.accept(i,style,cp));
            }
            int mid=width/2;
            if (prose && row.y()>=bodyStart) {
                int inset=25+Math.round(row.width()*row.scale()/2);
                mid=font.isBidirectional() ? left+w-inset : left+inset;
            }
            c.line(new AscensionCanvas.Line(text,row.width(),row.rgb(),row.scale()),mid,ry,alpha);
        }
        g.disableScissor();
        if (maxScroll>0) {
            int thumb=Math.max(9,span*span/content);
            int pos=start+(span-thumb)*scroll/maxScroll;
            g.fill(left+w-14,pos,left+w-12,pos+thumb,color(accent,opacity));
        }
        chapterDisplayed();
        action.visible=opacity>.85f && exit==0;
        super.extractRenderState(g,mx,my,partial);
    }
}
