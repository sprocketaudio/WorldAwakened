package net.sprocketgames.worldawakened.progression;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class JournalReadsTest {
    private static final Identifier A = Identifier.parse("test:a"), B = Identifier.parse("test:b");
    private static final Runnable CLEAN = () -> {};

    @Test void existingWorldAndNewTeamStartQuietlyButOfflineUnlocksPersistIndependently() {
        var data = new WorldAwakenedPlayerProgressionSavedData();
        UUID one = UUID.randomUUID(), two = UUID.randomUUID();
        var first = data.getOrCreate(one).journal;
        var second = data.getOrCreate(two).journal;
        var historical = Map.of(A, 1L);
        var shared = Map.of(A, 1L, B, 2L);
        assertTrue(first.unread("server", historical, CLEAN).isEmpty());
        assertTrue(second.unread("server", historical, CLEAN).isEmpty());
        var shown = first.unread("server", shared, CLEAN);
        assertEquals(Map.of(B,2L),shown);
        first.acknowledge("server",shown,shared,CLEAN);
        var restored = WorldAwakenedPlayerProgressionSavedData.fromTag(data.toTag());
        assertTrue(restored.getOrCreate(one).journal.unread("server",shared,CLEAN).isEmpty());
        var other = restored.getOrCreate(two).journal;
        assertTrue(other.unread("ftb:party",shared,CLEAN).isEmpty());
        assertEquals(shown,other.unread("server",shared,CLEAN));
        assertTrue(other.unread("ftb:party",shared,CLEAN).isEmpty());
    }

    @Test void staleReceiptCannotConsumeANewUnlockOrReintroduceResetProgress() {
        var reads = new JournalReads();
        reads.unread("solo",Map.of(),CLEAN);
        var shown = reads.unread("solo",Map.of(A,1L),CLEAN);
        var later = Map.of(A,2L,B,3L);
        reads.acknowledge("solo",shown,later,CLEAN);
        assertEquals(later,reads.unread("solo",later,CLEAN));
        reads.acknowledge("solo",Map.of(A,2L),later,CLEAN);
        assertEquals(Map.of(B,3L),reads.unread("solo",later,CLEAN));
        assertTrue(reads.unread("solo",Map.of(),CLEAN).isEmpty());
        assertEquals(later,reads.unread("solo",later,CLEAN));
    }

    @Test void invisibleDisabledAndMissingStagesNeverEnterTheJournalOrBanners() {
        assertFalse(PlayerJourney.visible(null));
        for (boolean enabled : new boolean[]{false,true}) {
            for (boolean visible : new boolean[]{false,true}) {
                var phase = org.mockito.Mockito.mock(net.sprocketgames.worldawakened.data.definition.StageDefinition.class);
                org.mockito.Mockito.when(phase.enabled()).thenReturn(enabled);
                org.mockito.Mockito.when(phase.visibleToPlayers()).thenReturn(visible);
                assertEquals(enabled && visible, PlayerJourney.visible(phase));
            }
        }
    }

    @Test void firstLoginTriggerAndSameMillisecondReunlockStillMarkUnread() {
        var reads = new JournalReads();
        var visible = Map.of(A,1L);
        reads.unread("team",visible,CLEAN);
        reads.unlocked("team",A,CLEAN);
        assertEquals(visible,reads.unread("team",visible,CLEAN));
        reads.acknowledge("team",visible,visible,CLEAN);
        assertTrue(reads.unread("team",visible,CLEAN).isEmpty());
        reads.unlocked("team",A,CLEAN);
        assertEquals(visible,reads.unread("team",visible,CLEAN));
    }
}
