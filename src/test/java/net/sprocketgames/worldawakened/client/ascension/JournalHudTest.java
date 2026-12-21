package net.sprocketgames.worldawakened.client.ascension;

import static org.junit.jupiter.api.Assertions.*;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig.Position;
import net.sprocketgames.worldawakened.network.ProgressHudPayload;
import org.junit.jupiter.api.Test;

class JournalHudTest {
    @Test void pressureWarningKeepsItsOriginalDurationAcrossRefreshAndLateJoin() {
        for (int seconds = 40; seconds > 0; seconds--) {
            var packet = new ProgressHudPayload("","pressure","",null,null,
                    seconds*1000L,seconds*1000L+90000,40000);
            assertEquals(seconds/40.0,packet.barFraction(0));
            if (seconds > 1) assertEquals((seconds-1)/40.0,packet.barFraction(1000),1e-9);
        }
        var transition = new ProgressHudPayload("","pressure","",null,null,500,90500,40000);
        assertEquals(1,transition.barFraction(500));
        assertEquals(0.5,transition.barFraction(45500));
        var active = new ProgressHudPayload("","pressure","",null,null,0,45000,90000);
        assertEquals(0.5,active.barFraction(0));
        var boss = new ProgressHudPayload("","pressure","",null,null,0,45000,90000,"",0.25f);
        assertEquals(0.25,boss.barFraction(1000));
    }

    @Test void fullStoryStartsAtFirstUnreadOrFirstChapterWhenCaughtUp() {
        assertEquals(1, NarrativeScreen.firstUnread(0));
        assertEquals(2, NarrativeScreen.firstUnread(0b1010));
        assertEquals(15, NarrativeScreen.firstUnread(1 << 14));
    }
    @Test void simultaneousBannersWaitForVisibleTicksAndChimeOnlyOnceEach() {
        var queue = new StageBanners<String>();
        queue.add("one");
        queue.add("two");
        for(int i=0;i<300;i++) assertFalse(queue.tick(false,8));
        for(int i=0;i<300;i++) assertFalse(queue.tick(true,8)); // HUD layer suppressed
        assertEquals(0, queue.millis());
        for(int i=0;i<160;i++) {
            queue.drawn();
            assertEquals(i==0,queue.tick(true,8));
        }
        assertEquals("one",queue.current());
        assertFalse(queue.tick(false,8));
        queue.drawn();
        assertFalse(queue.tick(true,8));
        assertEquals("two",queue.current());
        assertFalse(queue.tick(true,1)); // second banner has not rendered yet
        for(int i=0;i<=20;i++) {
            queue.drawn();
            assertEquals(i==0,queue.tick(true,1));
        }
        assertNull(queue.current());
        queue.add("reset");
        queue.clear();
        assertNull(queue.current());
    }

    @Test void allAnchorsStayOnScreenIncludingNarrowGuiAndLargeOffsets() {
        for (var pos : Position.values()) for (int width : new int[]{320,366,550,1920}) {
            for (int dx : new int[]{-4096,0,4096}) {
                var p = JournalIndicator.anchor(pos,width,240,102,dx,-dx,true,true,true,90);
                assertTrue(p.x()>=2 && p.x()+102<=width-2);
                assertTrue(p.y()>=2 && p.y()+22<=238);
            }
        }
        assertTrue(JournalIndicator.anchor(Position.LEFT_OF_HOTBAR,550,340,36,0,0,true,false,false,0).x()+36<275-120);
        assertTrue(JournalIndicator.anchor(Position.RIGHT_OF_HOTBAR,550,340,36,0,0,false,true,false,0).x()>275+120);
        assertTrue(JournalIndicator.anchor(Position.TOP_RIGHT,550,340,36,0,0,false,false,true,0).y()>52);
    }
}
