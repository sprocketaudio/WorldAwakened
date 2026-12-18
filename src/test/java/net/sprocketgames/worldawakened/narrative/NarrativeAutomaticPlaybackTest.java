package net.sprocketgames.worldawakened.narrative;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;

class NarrativeAutomaticPlaybackTest {
    private static NarrativeDefinition story(String id,int priority,String settings) {
        var json = JsonParser.parseString("""
                {"id":"test:%s","priority":%d,"pages":[{"lines":["Test story"]}]%s}
                """.formatted(id,priority,settings));
        return NarrativeDefinition.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
    }

    @Test void narrativeArtworkSizeIsOptionalAndBounded() {
        var regular = story("default",0,"");
        assertEquals(40,regular.pages().getFirst().imageSize());
        var illustrated = JsonParser.parseString("""
                {"id":"test:ending","pages":[{"image":"test:textures/gui/ending.png","image_size":384}]}
                """).getAsJsonObject();
        var definition = NarrativeDefinition.CODEC.parse(JsonOps.INSTANCE,illustrated).getOrThrow();
        assertEquals(384,definition.pages().getFirst().imageSize());
        var page = illustrated.getAsJsonArray("pages").get(0).getAsJsonObject();
        for (int size : new int[]{15,513}) {
            page.addProperty("image_size",size);
            assertTrue(NarrativeDefinition.CODEC.parse(JsonOps.INSTANCE,illustrated).error().isPresent());
        }
    }

    @Test void settingDefaultsOffAndRequiresABoolean() {
        assertFalse(story("default",0,"").allowWhileAscensionPending());
        assertTrue(story("opted_in",0,",\"allow_while_ascension_pending\":true").allowWhileAscensionPending());
        assertThrows(RuntimeException.class,() -> story("invalid",0,",\"allow_while_ascension_pending\":\"true\""));
    }

    @Test void advertisesTheHighestEligibleStoryWithoutTouchingThePendingCount() {
        var normal = story("normal",100,"");
        var ending = story("ending",10,",\"allow_while_ascension_pending\":true");
        var manual = story("manual",200,",\"presentation\":\"manual\",\"allow_while_ascension_pending\":true");
        var inbox = new NarrativeInbox(()->{});
        inbox.grant(normal);
        inbox.grant(manual);
        assertEquals("",Narratives.status(inbox,Map.of(normal.id(),normal,manual.id(),manual),"",0,2).next());

        inbox.grant(ending);
        var definitions = Map.of(normal.id(),normal,ending.id(),ending,manual.id(),manual);
        for (int pending : new int[]{1,2,7}) {
            var status = Narratives.status(inbox,definitions,"",0,pending);
            assertEquals(ending.id().toString(),status.next());
            assertEquals(pending,status.pending());
            assertEquals(3,status.stories());
        }
        assertEquals(normal.id().toString(),Narratives.status(inbox,definitions,"",0,0).next());
        assertFalse(Narratives.canAutoPlay(normal,NarrativeInbox.State.PENDING,true));
        assertFalse(Narratives.canAutoPlay(manual,NarrativeInbox.State.PENDING,true));
    }

    @Test void unviewedStorySurvivesReconnectButViewedAndCompletedStoriesNeverAutoPlayAgain() {
        var ending = story("ending",0,",\"allow_while_ascension_pending\":true");
        var definitions = Map.of(ending.id(),ending);
        var inbox = new NarrativeInbox(()->{});
        assertTrue(inbox.grant(ending));
        var restored = restore(inbox);
        assertEquals(ending.id().toString(),Narratives.status(restored,definitions,"",0,2).next());
        assertTrue(Narratives.canAutoPlay(ending,restored.state(ending.id()),true));
        assertTrue(restored.advance(ending.id(),false));
        assertFalse(restored.advance(ending.id(),false));
        restored = restore(restored);
        assertEquals(NarrativeInbox.State.VIEWED,restored.state(ending.id()));
        assertEquals("",Narratives.status(restored,definitions,"",0,2).next());
        assertFalse(Narratives.canAutoPlay(ending,restored.state(ending.id()),true));
        assertFalse(restored.grant(ending));
        assertTrue(restored.advance(ending.id(),true));
        restored = restore(restored);
        assertTrue(ending.replay());
        assertFalse(restored.grant(ending));
        assertFalse(restored.advance(ending.id(),true));
        assertFalse(Narratives.canAutoPlay(ending,restored.state(ending.id()),true));
    }

    @Test void recentIncomingAndOutgoingCombatBothDelayPlayback() {
        var player = mock(ServerPlayer.class);
        player.tickCount = 250;
        when(player.getLastHurtByMobTimestamp()).thenReturn(151,150,150);
        when(player.getLastHurtMobTimestamp()).thenReturn(0,151,150);
        assertFalse(Narratives.safeFromCombat(player));
        assertFalse(Narratives.safeFromCombat(player));
        assertTrue(Narratives.safeFromCombat(player));
    }

    private static NarrativeInbox restore(NarrativeInbox inbox) {
        var saved = new CompoundTag();
        inbox.save(saved);
        var restored = new NarrativeInbox(()->{});
        restored.load(saved);
        return restored;
    }
}
