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

    @Test void latestEligibleUnlockWinsWithoutChangingCumulativeStages() {
        var codec = net.sprocketgames.worldawakened.data.definition.StageDefinition.CODEC;
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var first = codec.parse(ops,com.google.gson.JsonParser.parseString("""
                {"id":"test:a","display_name":"Start","sort_index":90}
                """)).getOrThrow();
        var second = codec.parse(ops,com.google.gson.JsonParser.parseString("""
                {"id":"test:b","display_name":"Next"}
                """)).getOrThrow();
        var optional = codec.parse(ops,com.google.gson.JsonParser.parseString("""
                {"id":"test:optional","display_name":"Challenge","journal_current":false}
                """)).getOrThrow();
        var active = java.util.List.of(optional,first,second);
        assertTrue(first.journalCurrent());
        assertTrue(PlayerJourney.visible(optional));
        assertEquals(second,PlayerJourney.latest(active,Map.of(A,10L,B,20L,optional.id(),30L)));
        assertEquals(first,PlayerJourney.latest(active,Map.of(A,10L,B,10L)));
        assertNull(PlayerJourney.latest(java.util.List.of(optional),Map.of()));
        assertEquals(3,active.size());
    }

    @Test void claimHistoryAndDeferredIntroSurviveSaveAndOldRecordsStillLoad() {
        var data = new WorldAwakenedPlayerProgressionSavedData();
        var owner = UUID.randomUUID();
        var state = data.getOrCreate(owner);
        var offer = net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionOfferRuntime.pending(
                "wao_abcdefgh",A,"test",1L,java.util.List.of(B),java.util.List.of());
        state.resolvedAscensionOfferInstances().put(offer.instanceId(),offer.resolve(B,2L));
        state.chosenAscensionRewards().add(B);
        var old = WorldAwakenedPlayerProgressionSavedData.fromTag(data.toTag()).getOrCreate(owner);
        assertTrue(old.claimHistory().isEmpty());
        assertTrue(old.chosenAscensionRewards().contains(B));

        var deferred = offer.withInstanceId("wao_12345678");
        state.pendingAscensionOfferInstances().put(deferred.instanceId(),deferred);
        state.viewedOffers().add(deferred.instanceId());
        var text = net.minecraft.network.chat.Component.literal("Old signal").withStyle(net.minecraft.ChatFormatting.ITALIC);
        var choice = new net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice(
                B.toString(),text,text,"item:minecraft:book","rare",text,123,
                java.util.List.of(new net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Effect(
                        "worldawakened.ascension.effect.xp_gain_bonus","+10%",1)),text);
        var claim = new net.sprocketgames.worldawakened.ascension.ClaimSnapshot(text,text,"test:theme",choice);
        state.claimHistory().put(offer.instanceId(),claim);
        var restored = WorldAwakenedPlayerProgressionSavedData.fromTag(data.toTag()).getOrCreate(owner);
        assertEquals(claim,restored.claimHistory().get(offer.instanceId()));
        assertTrue(restored.viewedOffers().contains(deferred.instanceId()));
        assertTrue(restored.chosenAscensionRewards().contains(B));
    }

}
