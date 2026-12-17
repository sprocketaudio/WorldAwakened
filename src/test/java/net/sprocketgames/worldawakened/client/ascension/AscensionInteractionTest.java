package net.sprocketgames.worldawakened.client.ascension;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.*;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionResultPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice;

class AscensionInteractionTest {
    private final WorldAwakenedOpenAscensionOfferPayload offer = new WorldAwakenedOpenAscensionOfferPayload(
            "instance","A title","A description","","worldawakened:default", List.of(
            new Choice("one","One","","","","",-1,List.of()),
            new Choice("two","Two","","","","",-1,List.of())));

    @Test
    void inspectionHasNoSelectableChoiceOrRequestEvenIfActivated() {
        var display = new WorldAwakenedOpenAscensionOfferPayload("",offer.titleText(),offer.descriptionText(),
                offer.theme(),offer.globalTheme(),List.of(offer.choices().getFirst()),0);
        var review = new AscensionSession(display,false);
        review.select(0);
        assertEquals(-1,review.selected());
        assertNull(review.confirm());
        assertFalse(review.waiting());
    }

    @Test
    void previewsNeverGenerateRequestsEvenAfterSelection() {
        var preview = new AscensionSession(offer,true);
        assertNull(preview.confirm());
        assertFalse(preview.complete());
        preview.select(1);
        assertNull(preview.confirm());
        assertTrue(preview.complete());
        assertFalse(preview.waiting());
    }

    @Test
    void onlyAServerReplyMatchingAllThreeKeysCompletesAClaim() {
        var s = new AscensionSession(offer,false);
        assertNull(s.confirm());
        s.select(0);
        s.select(1);
        var request = s.confirm();
        assertEquals("two",request.rewardId());
        assertNull(s.confirm());
        s.select(0);
        assertEquals(1,s.selected());
        String id = request.requestId();
        assertFalse(s.receive(new WorldAwakenedAscensionResultPayload("other","two",id,true,"",false)));
        assertFalse(s.receive(new WorldAwakenedAscensionResultPayload("instance","one",id,true,"",false)));
        assertFalse(s.receive(new WorldAwakenedAscensionResultPayload("instance","two","old",true,"",false)));
        assertFalse(s.complete());
        assertTrue(s.waiting());
        assertTrue(s.receive(new WorldAwakenedAscensionResultPayload("instance","two",id,false,"denied",false)));
        assertEquals("denied",s.failure());
        assertEquals(-1,s.selected());
        s.select(0);
        var second = s.confirm();
        assertNotEquals(id,second.requestId());
        assertFalse(s.receive(new WorldAwakenedAscensionResultPayload("instance","two",id,true,"",false)));
        var success = new WorldAwakenedAscensionResultPayload("instance","one",second.requestId(),true,"",false);
        assertTrue(s.receive(success));
        assertFalse(s.receive(success));
        assertTrue(s.complete());
        assertNull(s.confirm());
    }

    @Test
    void staleOfferStaysClosedAfterRejection() {
        var s = new AscensionSession(offer,false);
        s.select(1);
        String id = s.confirm().requestId();
        assertTrue(s.receive(new WorldAwakenedAscensionResultPayload("instance","two",id,false,"stale",true)));
        s.select(0);
        assertNull(s.confirm());
        assertFalse(s.complete());
    }

    @Test
    void wholePixelMagnificationFitsLargeAndUltrawideWindows() {
        assertEquals(1, AscensionLayout.magnification(320,240));
        assertEquals(1, AscensionLayout.magnification(1200,540));
        assertEquals(2, AscensionLayout.magnification(1280,720));
        assertEquals(3, AscensionLayout.magnification(1920,1080));
        assertEquals(4, AscensionLayout.magnification(3440,1440));
    }

    @Test
    void layoutKeepsAllCardsAndControlsReachable() {
        for (int[] size : new int[][]{{320,240},{426,240},{550,340},{854,480},{1920,1080},{3440,1440}}) {
            for (int count : new int[]{1,2,3,4,5,17,64}) {
                var l = AscensionLayout.fit(size[0],size[1],count,AscensionThemes.SAFE.layout());
                if (count == 3 && size[0]>=426) assertEquals(3,l.columns());
                for (int i = 0; i<count; i++) {
                    var box = l.card(i,i/l.columns());
                    assertTrue(box.x()>0 && box.x()+box.w()<l.width());
                    assertTrue(box.y()>l.descriptionY()+9);
                    assertTrue(box.y()+box.h()<l.footer()-15);
                    assertTrue(l.footer()-box.y()-box.h()<=42);
                    assertTrue(box.contains(box.cx(),box.cy(),1.025f,5));
                }
                var left = l.button(AscensionLayout.LATER);
                var middle = l.button(AscensionLayout.CONFIRM);
                var right = l.button(AscensionLayout.DETAILS);
                assertTrue(left.x() >= 0 && left.x()+left.w() < middle.x());
                assertTrue(middle.x()+middle.w() < right.x() && right.x()+right.w() <= l.width());
                assertTrue(l.footer()+l.buttonHeight() <= l.height());
            }
        }
    }

    @Test
    void inspectKeepsIconAndTextSeparateAtEveryScale() {
        for (int[] size : new int[][]{{320,240},{330,240},{550,340},{800,450},{1024,600}}) {
            var layout = AscensionLayout.fit(size[0],size[1],5,AscensionThemes.SAFE.layout());
            for (int frame : new int[]{36,72,96}) {
                var g = RewardDetails.Geometry.fit(layout,frame,2,42);
                var panel = g.panel();
                assertTrue(g.iconY()-g.frame()/2 > panel.y());
                assertTrue(g.iconY()+(g.frame()+1)/2 < g.insetY());
                assertTrue(g.insetY() < g.textY());
                assertTrue(RewardDetails.Geometry.textWidth(layout) <= panel.w()-44);
                assertEquals(2,g.pinned());
                assertTrue(g.visible()>=3);
                assertTrue(g.bodyY()+g.visible()*g.pitch() <= panel.y()+panel.h()-12);
                assertTrue(panel.y()+panel.h() < layout.footer());
                assertEquals(42,g.pinned()+g.maxScroll()+g.visible());
            }
        }
    }

    @Test
    void inspectAllowsLongHeadingsAndAllOverflowToScroll() {
        var layout = AscensionLayout.fit(330,240,5,AscensionThemes.SAFE.layout());
        var many = RewardDetails.Geometry.fit(layout,72,20,50);
        assertEquals(0,many.pinned());
        int fit = many.visible();
        assertEquals(0,RewardDetails.Geometry.fit(layout,72,1,fit).maxScroll());
        assertEquals(1,RewardDetails.Geometry.fit(layout,72,1,fit+1).maxScroll());
        assertEquals(0,RewardDetails.Geometry.fit(layout,72,1,3).maxScroll());
    }

    @Test
    void frameRateIndependentCurvesReverseWithoutJumping() {
        var motion = new Motion(Set.of(Style.STAGGER),160,0,80,4,1.03f,0,Easing.LINEAR,Direction.UP);
        assertEquals(.5f,motion.at(80,0));
        assertEquals(0,motion.at(80,1));
        var hover = new AscensionAnimation.Channel();
        assertEquals(0,hover.value(0,true,motion,false));
        assertEquals(.5f,hover.value(80,false,motion,false));
        assertEquals(.25f,hover.value(160,true,motion,false));
        assertEquals(1,hover.value(320,true,motion,false));
        for (var easing : Easing.values()) {
            assertEquals(0f,easing.apply(0),.0001f);
            assertEquals(1f,easing.apply(1),.0001f);
        }
        for (int i=0;i<500;i++) assertTrue(Float.isFinite(hover.value(321+i,i%2==0,motion,false)));
        assertEquals(0,hover.value(821,false,motion,true));
    }

    @Test
    void noMotionStillRequiresConfirmationAndLeavesTimeToReadSuccess() {
        var anim = new AscensionAnimation(AscensionThemes.SAFE,0,false,WorldAwakenedClientConfig.Motion.OFF);
        assertFalse(anim.opening(0,5));
        assertFalse(anim.done(1500));
        anim.success(1500);
        assertFalse(anim.done(1500));
        assertEquals(0,anim.phase("exit",1500,0));
        assertTrue(anim.done(2500));
        var reduced = new AscensionAnimation(AscensionThemes.SAFE,0,false,WorldAwakenedClientConfig.Motion.REDUCED);
        assertFalse(reduced.full);
        assertFalse(reduced.off);
    }
}
