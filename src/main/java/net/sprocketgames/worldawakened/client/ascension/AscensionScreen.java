package net.sprocketgames.worldawakened.client.ascension;

import static net.sprocketgames.worldawakened.client.ascension.AscensionLayout.*;
import static net.sprocketgames.worldawakened.client.ascension.AscensionPresentation.PREFIX;
import static org.lwjgl.glfw.GLFW.*;

import java.util.ArrayList;
import java.util.List;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionResultPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;

public final class AscensionScreen extends Screen {
    private static final int[] BUTTONS = {LATER,CONFIRM,DETAILS,PREVIOUS,NEXT,REPLAY};
    private final AscensionSession session;
    private final Screen parent;
    private AscensionPresentation view;
    private AscensionAnimation animation;
    private AscensionAudio audio;
    private OfferIntro intro;
    private boolean readOnly;
    private int skipKey = GLFW_KEY_UNKNOWN;
    private int resourceGeneration, page, focus = NONE, pressed = NONE, detail = NONE, scroll;
    private int magnification = 1, lastCard = NONE;
    private int lastX = Integer.MIN_VALUE, lastY;
    private boolean keyboard, firstFrame = true;
    private long requested;

    private AscensionScreen(Screen parent, WorldAwakenedOpenAscensionOfferPayload offer, boolean preview) {
        super(offer.titleText());
        this.parent = parent;
        session = new AscensionSession(offer,preview);
    }

    static void inspect(Screen parent, WorldAwakenedOpenAscensionOfferPayload offer) {
        if (offer.choices().size()!=1) return;
        var screen = new AscensionScreen(parent,offer,false);
        screen.readOnly = true;
        screen.detail = 0;
        Minecraft.getInstance().setScreen(screen);
    }

    public static void preview(Screen parent, WorldAwakenedOpenAscensionOfferPayload offer) {
        if (!offer.choices().isEmpty()) Minecraft.getInstance().setScreen(new AscensionScreen(parent,offer,true));
    }

    public static void open(WorldAwakenedOpenAscensionOfferPayload offer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || offer.choices().isEmpty() || mc.screen instanceof NarrativeScreen) return;
        if (mc.screen instanceof AscensionScreen current && !current.session.preview
                && current.session.offer.instanceId().equals(offer.instanceId())
                && current.session.offer.revision() == offer.revision()) return;
        mc.setScreen(new AscensionScreen(null,offer,false));
    }

    private static long now() { return System.nanoTime()/1_000_000L; }

    private WorldAwakenedClientConfig.Motion motion() {
        var mode = WorldAwakenedClientConfig.ASCENSION_MOTION.get();
        if (mode == WorldAwakenedClientConfig.Motion.FULL && minecraft.options.screenEffectScale().get() < .5) {
            return WorldAwakenedClientConfig.Motion.REDUCED;
        }
        return mode;
    }

    @Override
    protected void init() {
        rebuild(AscensionThemes.resolve(session.offer.theme(),session.offer.globalTheme()));
    }

    private void rebuild(AscensionTheme theme) {
        resourceGeneration = AscensionThemes.generation();
        int anchor = detail >= 0 ? detail : session.selected() >= 0 ? session.selected() : focus >= 0 ? focus
                : view == null ? 0 : page * view.layout.columns();
        try {
            magnification = AscensionLayout.magnification(width,height);
            var layout = AscensionLayout.fit(Math.ceilDiv(width,magnification),Math.ceilDiv(height,magnification),
                    session.offer.choices().size(),theme.layout());
            view = new AscensionPresentation(theme,font,layout,session);
            page = Math.min(layout.pages()-1,anchor / layout.columns());
            view.page(page);
            if (focus >= 0 && focus / layout.columns() != page) focus = anchor;
            if (detail >= 0) {
                view.openDetails(detail);
                scroll = Math.min(scroll,view.maxScroll());
            }
            audio = new AscensionAudio(theme);
            if (animation == null || theme == AscensionThemes.SAFE) {
                boolean reopened = readOnly || session.offer.reopened();
                animation = new AscensionAnimation(theme,now(),reopened,motion());
                intro = !reopened
                        && !session.offer.description().isBlank() ? new OfferIntro(view) : null;
                if (readOnly || theme == AscensionThemes.SAFE) animation.skip();
                if (session.complete()) animation.success(now());
            } else if (intro!=null) {
                var previous = intro;
                intro = new OfferIntro(view);
                intro.restorePage(previous);
            }
        } catch (RuntimeException failure) {
            if (theme == AscensionThemes.SAFE) throw failure;
            fallback(failure);
        }
    }

    private void fallback(RuntimeException failure) {
        LogUtils.getLogger().warn("Cannot display Ascension theme {}. Using basic controls.",
                session.offer.theme(),failure);
        rebuild(AscensionThemes.SAFE);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics, int mx, int my, float tick) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mx, int my, float tick) {
        if (resourceGeneration != AscensionThemes.generation()) {
            boolean won = session.complete();
            var reading = intro;
            animation = null;
            init();
            if (reading!=null && intro!=null) intro.restorePage(reading);
            if (intro==null) animation.skip();
            if (won) animation.success(now());
        }
        long time = now();
        if (firstFrame) {
            firstFrame = false;
            audio.play("open",time);
        }
        boolean moved = mx != lastX || my != lastY;
        lastX = mx;
        lastY = my;
        if (moved) keyboard = false;
        if (intro==null && !keyboard && !session.complete() && !animation.opening(time,view.layout.columns())) {
            setFocus(hit(mx,my),false);
        }
        graphics.pose().pushMatrix();
        graphics.pose().scale(magnification,magnification);
        try {
            draw(new AscensionCanvas(graphics,view.theme,font,minecraft.options.highContrast().get(),view.layout.center()),time);
        } catch (RuntimeException failure) {
            if (view.theme == AscensionThemes.SAFE) throw failure;
            fallback(failure);
        } finally {
            graphics.pose().popMatrix();
        }
        if (intro==null && detail<0 && view.cards.containsKey(focus)) {
            var lines = view.cards.get(focus).extraEffects;
            if (!lines.isEmpty() && lines.size()*10<height-32) {
                var box = view.layout.card(focus,page);
                graphics.setTooltipForNextFrame(font,lines,box.cx()*magnification,box.cy()*magnification);
            }
        }
        if (intro==null && view.clippedLabels.containsKey(focus)) {
            var box = view.layout.button(focus);
            var full = AscensionCanvas.styled(view.theme,view.clippedLabels.get(focus));
            graphics.setTooltipForNextFrame(font,font.split(full,Math.min(300,width-32)),
                    box.cx()*magnification,box.y()*magnification);
        }
    }

    private void draw(AscensionCanvas c, long time) {
        float alpha = animation.celebrating() ? 1-animation.phase("exit",time,0) : animation.phase("background",time,0);
        boolean particles = animation.full && WorldAwakenedClientConfig.ASCENSION_PARTICLES.get()
                && minecraft.options.particles().get() != ParticleStatus.MINIMAL;
        view.backdrop(c,time,alpha,particles);
        if (detail >= 0) {
            view.drawDetails(c,scroll,focus,pressed);
            return;
        }
        if (intro!=null) {
            intro.draw(c,animation.elapsed(time),animation.full);
            return;
        }
        view.header(c,time,animation);
        int first = page * view.layout.columns(), end = view.layout.end(page);
        // Draw the chosen card last as it moves across the row.
        int chosen = session.selected();
        for (int i = first; i < end; i++) if (i != chosen) drawCard(c,i,first,time,particles);
        if (chosen >= first && chosen < end) drawCard(c,chosen,first,time,particles);
        view.footer(c,session,animation,time,focus,pressed,false);
    }

    private void drawCard(AscensionCanvas c, int i, int first, long time, boolean particles) {
        RewardCard card = view.cards.get(i);
        if (!card.revealed && !session.complete() && animation.phase("reveal",time,i-first) > 0) {
            card.revealed = true;
            if (animation.full) audio.reveal(session.offer.choices().get(i).rarityId(),time);
        }
        card.draw(c,view.layout.card(i,page),i-first,focus == i,session.selected() == i,
                session.selected() >= 0 && session.selected() != i,session.waiting(),animation,time,particles);
    }

    @Override public void tick() {
        if (session.complete() && animation.done(now())) {
            if (session.preview) replay();
            else onClose();
        } else if (session.waiting() && now() - requested > 30000) {
            // Never retry a request with an unknown outcome.
            message(PREFIX+"timeout");
            onClose();
        }
    }

    private void replay() {
        if (session.preview) preview(parent,session.offer);
    }

    private boolean available(int target) {
        if (detail >= 0) return target == CONFIRM || target == LATER && scroll>0 || target == DETAILS && scroll<view.maxScroll();
        if (target == REPLAY) return session.preview;
        if (target == LATER) return true;
        if (session.locked()) return false;
        return switch (target) {
            case CONFIRM -> session.selected() >= 0;
            case PREVIOUS -> page > 0;
            case NEXT -> page+1 < view.layout.pages();
            case DETAILS -> true;
            default -> target >= page*view.layout.columns() && target < view.layout.end(page);
        };
    }

    private int hit(double x, double y) {
        x /= magnification;
        y /= magnification;
        for (int id : BUTTONS) if (available(id) && view.layout.button(id).contains(x,y)) return id;
        if (detail >= 0 || session.locked()) return NONE;
        for (int i = page*view.layout.columns(); i<view.layout.end(page); i++) {
            if (view.cards.get(i).hit(view.layout.card(i,page),x,y,focus==i)) return i;
        }
        return NONE;
    }

    private void setFocus(int id, boolean byKeyboard) {
        keyboard = byKeyboard;
        if (focus == id) return;
        focus = id;
        if (id >= 0) {
            lastCard = id;
            audio.play("hover",now());
        }
        if (byKeyboard) triggerImmediateNarration(true);
    }

    private void showPage(int next) {
        if (next < 0 || next >= view.layout.pages() || session.locked()) return;
        page = next;
        view.page(page);
        setFocus(page*view.layout.columns(),true);
    }

    private void showDetails(int index) {
        if (session.locked()) return;
        pressed = NONE;
        detail = index;
        scroll = 0;
        view.openDetails(index);
        setFocus(CONFIRM,true);
        triggerImmediateNarration(false);
    }

    private void hideDetails() {
        // Back and Confirm share a position. A press must never carry across screens.
        pressed = NONE;
        if (readOnly) {
            minecraft.setScreen(parent);
            return;
        }
        int old = detail;
        detail = NONE;
        view.closeDetails();
        setFocus(old,true);
    }

    private void activate(int target) {
        if (!available(target) || readOnly && detail<0) return;
        if (detail >= 0) {
            if (target == CONFIRM) hideDetails();
            else scroll = Math.clamp(scroll + (target == LATER ? -1 : 1)*Math.max(1,view.visibleRows()-1),0,view.maxScroll());
            return;
        }
        switch (target) {
            case LATER -> onClose();
            case DETAILS -> showDetails(detailIndex());
            case PREVIOUS -> showPage(page-1);
            case NEXT -> showPage(page+1);
            case REPLAY -> replay();
            case CONFIRM -> {
                if (session.selected()/view.layout.columns() != page) {
                    showPage(session.selected()/view.layout.columns());
                    return;
                }
                requested = now();
                audio.play("confirm",requested);
                var packet = session.confirm();
                view.refresh(session);
                focus = NONE;
                if (session.preview) success();
                else if (packet != null) ClientPacketDistributor.sendToServer(packet);
                triggerImmediateNarration(false);
            }
            default -> {
                if (target == session.selected()) return;
                audio.play(session.selected() >= 0 ? "change" : "select",now());
                session.select(target);
                view.refresh(session);
                focus = target;
                triggerImmediateNarration(false);
            }
        }
    }

    private int detailIndex() {
        if (focus >= 0) return focus;
        if (session.selected() >= 0 && session.selected()/view.layout.columns()==page) return session.selected();
        if (lastCard >= 0 && lastCard / view.layout.columns() == page) return lastCard;
        return page * view.layout.columns();
    }

    public void receive(WorldAwakenedAscensionResultPayload reply) {
        if (readOnly || !session.receive(reply)) return;
        view.refresh(session);
        if (reply.success()) success();
        else {
            message(reply.messageKey());
            if (reply.close()) onClose();
        }
        triggerImmediateNarration(false);
    }

    private void success() {
        animation.success(now());
        audio.play("success",now());
    }

    private void message(String key) {
        if (minecraft.player != null) minecraft.player.sendSystemMessage(Component.translatable(key));
    }

    private void advanceIntro() {
        pressed = NONE;
        if (!intro.advance()) {
            intro = null;
            animation.beginCards(now());
        }
    }

    private boolean intercept() {
        if (session.complete()) {
            if (session.preview) replay();
            else onClose();
            return true;
        }
        if (animation.opening(now(),view.layout.columns())) {
            intro = null;
            pressed = NONE;
            animation.skip();
            return true;
        }
        return false;
    }

    @Override public void onClose() {
        if (detail >= 0) hideDetails();
        else minecraft.setScreen(parent);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button()!=0) return false;
        if (intro!=null) {
            advanceIntro();
            return true;
        }
        if (intercept()) return true;
        pressed = hit(event.x(),event.y());
        if (pressed >= 0) activate(pressed);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button()!=0) return false;
        int id = pressed;
        pressed = NONE;
        if (id < 0 && id != NONE && hit(event.x(),event.y()) == id) activate(id);
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (intro!=null || dy == 0 || session.locked()) return false;
        int delta = dy > 0 ? -1 : 1;
        if (detail >= 0) scroll = Math.clamp(scroll + delta*2,0,view.maxScroll());
        else if (view.layout.pages()>1) showPage(page+delta);
        return true;
    }

    @Override public boolean keyReleased(KeyEvent event) {
        if (event.key()==skipKey) skipKey = GLFW_KEY_UNKNOWN;
        return super.keyReleased(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key==skipKey) return true;
        if (key == GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (session.preview && key == GLFW_KEY_R) { replay(); return true; }
        if (intro!=null) {
            if (key==GLFW_KEY_SPACE || key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER) {
                skipKey = key;
                advanceIntro();
            }
            return true;
        }
        if (key != GLFW_KEY_TAB && (key < GLFW_KEY_RIGHT || key > GLFW_KEY_PAGE_DOWN)
                && key != GLFW_KEY_SPACE && key != GLFW_KEY_ENTER && key != GLFW_KEY_KP_ENTER && key != GLFW_KEY_D) return false;
        if (intercept()) { skipKey = key; return true; }
        if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE) {
            activate(focus);
        } else if (key == GLFW_KEY_TAB) {
            List<Integer> targets = new ArrayList<>();
            for (int i = page*view.layout.columns(); i<view.layout.end(page); i++) if (available(i)) targets.add(i);
            for (int id : BUTTONS) if (available(id)) targets.add(id);
            int at = targets.indexOf(focus);
            if (!targets.isEmpty()) setFocus(targets.get(Math.floorMod((at<0 && event.hasShiftDown()?0:at)
                    + (event.hasShiftDown()?-1:1),targets.size())),true);
        } else if (detail >= 0) {
            if (key == GLFW_KEY_D) hideDetails();
            else {
                int delta = key == GLFW_KEY_UP || key == GLFW_KEY_LEFT || key == GLFW_KEY_PAGE_UP ? -1 : 1;
                scroll = Math.clamp(scroll + delta*(key==GLFW_KEY_PAGE_UP || key==GLFW_KEY_PAGE_DOWN ? view.visibleRows() : 1),0,view.maxScroll());
            }
        } else if (session.waiting()) {
            setFocus(LATER,true);
        } else if (key == GLFW_KEY_D) showDetails(detailIndex());
        else if (key == GLFW_KEY_PAGE_UP || key == GLFW_KEY_PAGE_DOWN) showPage(page+(key==GLFW_KEY_PAGE_UP?-1:1));
        else if (key == GLFW_KEY_DOWN) setFocus(session.selected()>=0 ? CONFIRM : DETAILS,true);
        else if (key == GLFW_KEY_UP) setFocus(detailIndex(),true);
        else if (focus == LATER || focus == CONFIRM || focus == DETAILS) {
            int next = focus == CONFIRM ? (key == GLFW_KEY_LEFT ? LATER : DETAILS) : CONFIRM;
            setFocus(available(next) ? next : focus == LATER ? DETAILS : LATER,true);
        } else {
            int i = focus < 0 ? page*view.layout.columns() : Math.floorMod(focus+(key==GLFW_KEY_LEFT?-1:1),view.layout.count());
            if (i/view.layout.columns()!=page) showPage(i/view.layout.columns());
            setFocus(i,true);
        }
        return true;
    }

    @Override public Component getNarrationMessage() {
        if (view == null) return super.getNarrationMessage();
        if (intro!=null) return session.offer.titleText().copy().append(". ")
                .append(session.offer.descriptionText()).append(". ").append(view.translated("continue"));
        var text = (readOnly ? Component.empty() :
                Component.literal(view.translated(session.complete()?"complete":"heading")).append(". "))
                .append(session.offer.titleText()).append(". ").append(session.offer.descriptionText());
        if (session.preview) text.append(". ").append(Component.translatable(PREFIX+"preview"));
        if (session.waiting()) text.append(". ").append(Component.literal(view.translated("waiting")));
        if (!session.failure().isEmpty()) text.append(". ").append(Component.translatable(session.failure()));
        int index = detail >= 0 ? detail : focus >= 0 ? focus : session.selected();
        if (index >= 0) {
            var choice = session.offer.choices().get(index);
            text.append(". ").append(choice.nameText()).append(". ").append(choice.rarityText())
                    .append(". ").append(choice.descriptionText()).append(". ").append(choice.flavour());
            for (var effect : choice.effects()) text.append(". ").append(effect.text());
        }
        if (!session.complete() && !readOnly) {
            text.append(". ").append(Component.translatable(PREFIX+"permanent"));
            if (session.selected()>=0) text.append(". ").append(Component.translatable(PREFIX+"selection",
                    session.offer.choices().get(session.selected()).nameText()));
            if (focus < 0 && focus != NONE) text.append(". ").append(Component.literal(view.translated(
                    switch (focus) {
                        case LATER -> detail>=0 ? "up" : session.preview ? "back" : "later";
                        case DETAILS -> detail>=0 ? "down" : "details";
                        case REPLAY -> "replay";
                        case PREVIOUS -> "prev";
                        case NEXT -> "next";
                        default -> detail>=0 ? "back" : "confirm";
                    })));
        }
        return text;
    }

    @Override protected Component getUsageNarration() { return readOnly ? Component.empty() : Component.translatable(PREFIX+"usage"); }
}
