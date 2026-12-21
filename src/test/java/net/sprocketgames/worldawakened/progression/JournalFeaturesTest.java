package net.sprocketgames.worldawakened.progression;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static net.sprocketgames.worldawakened.mutator.WorldAwakenedMutationProvenance.*;
import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.narrative.*;
import org.junit.jupiter.api.Test;

class JournalFeaturesTest {
    private static final Identifier A = Identifier.parse("test:a"), B = Identifier.parse("test:b");

    private static JsonObject json(String input) {
        return JsonParser.parseString(input.replace((char)39, '"')).getAsJsonObject();
    }

    private static NarrativeDefinition story(String options) {
        return NarrativeDefinition.CODEC.parse(JsonOps.INSTANCE, json(
                "{'id':'test:a','pages':[{'lines':[{'translate':'note','italic':true}]}]" + options + "}")).getOrThrow();
    }

    private static JournalDefinition recap(String name, int order, boolean branch, String conditions) {
        return JournalDefinition.CODEC.parse(JsonOps.INSTANCE, json(
                "{'kind':'recap','body':'The river is quiet.','id':'test:" + name + "','order':" + order
                + ",'branch':" + branch + ",'conditions':[" + conditions + "]}")).getOrThrow();
    }

    static String gate(String type, String key) {
        return "{'type':'worldawakened:" + type + "','parameters':{'" + key + "':'test:a'}}";
    }

    @Test void schemaRejectsTyposUnsafeOrderUnknownConditionsAndIncompletePages() {
        assertThrows(RuntimeException.class, () -> story(",'repeat':true"));
        assertThrows(RuntimeException.class, () -> story(",'presentation':'force'"));
        assertThrows(RuntimeException.class, () -> recap("later", 3, false, ""));
        assertThrows(RuntimeException.class, () -> recap("later", 3, false, gate("maybe","flag")));
        assertThrows(RuntimeException.class, () -> JournalDefinition.parse(json(
                "{'id':'test:a','kind':'bestiary','tell':'A splash','observation':'It swims'}")));
        assertThrows(RuntimeException.class, () -> NarrativeDefinition.parse(json(
                "{'id':'test:a','pages':[{'title':'Test','pulses_ms':[100,101]}]}")));
        var story = story(",'theme':'test:missing','presentation':'manual'");
        assertFalse(story.automatic());
        assertTrue(story.pages().getFirst().lines().getFirst().text().getStyle().isItalic());
    }

    @Test void latestEntryMatchesOnlyItsOwnChapterAndRequiresTheOriginalView() {
        var source = json("{'kind':'recap','id':'test:story','body':'Summary','conditions':["
                + gate("stage_unlocked","stage")+","+gate("player_flag","flag")+","
                + gate("stage_unlocked","stage").replace("test:a","test:b")
                + "],'chapters':[{'body':'Earlier'},{'body':'Latest'}]}");
        var entry = JournalDefinition.parse(source);
        assertEquals(1, entry.displayedChapter(B));
        assertEquals(0, entry.displayedChapter(A));
        assertEquals(-1, entry.displayedChapter(Identifier.parse("test:other")));
        var view = new PlayerJourney.ChapterView(B, 42L, entry, entry.displayedChapter(B));
        assertTrue(view.matches(Map.of(B,42L), entry));
        assertFalse(view.matches(Map.of(B,43L), entry));
        assertFalse(view.matches(Map.of(), entry));
        assertFalse(view.matches(Map.of(B,42L), JournalDefinition.parse(source)));
        assertFalse(view.matches(Map.of(B,42L), null));
        assertEquals(1, entry.unreadChapters(Set.of(entry.chapterKeys().get(view.index()))));
        source.getAsJsonArray("conditions").remove(2);
        assertEquals(-1, JournalDefinition.parse(source).displayedChapter(A));
        source.getAsJsonArray("conditions").add(json(gate("stage_unlocked","stage")));
        assertEquals(-1, JournalDefinition.parse(source).displayedChapter(A));
    }

    @Test void chapterReadsSurviveRestartAndFollowProseAcrossRecapVariants() {
        var first = JournalDefinition.parse(json("""
            {'id':'test:early','kind':'recap','body':'Intro','chapters':[
                {'title':'North','body':'Ice'}, {'title':'South','body':'Sun'}]}
            """));
        var later = JournalDefinition.parse(json("""
            {'id':'test:late','kind':'recap','body':'Different recap','chapters':[
                {'title':'South','body':'Sun'}, {'title':'North','body':['Ice'],'image':'test:ice.png'},
                {'title':'North','body':'Thaw'}]}
            """));
        var data = new WorldAwakenedPlayerProgressionSavedData();
        var reader = UUID.randomUUID();
        var seen = data.getOrCreate(reader).readChapters;
        assertEquals(3, first.unreadChapters(seen));
        seen.add(first.chapterKeys().getFirst());
        var restored = WorldAwakenedPlayerProgressionSavedData.fromTag(data.toTag());
        assertEquals(2, first.unreadChapters(restored.getOrCreate(reader).readChapters));
        assertEquals(5, later.unreadChapters(restored.getOrCreate(reader).readChapters));
        assertEquals(7, later.unreadChapters(restored.getOrCreate(UUID.randomUUID()).readChapters));
        assertEquals(0, recap("short",0,false,"").unreadChapters(seen));
    }

    @Test void recapCompilesFormattedParagraphsAndOptionalIllustratedChaptersInOrder() {
        var source = json("""
            {'kind':'recap','id':'test:a','body':['First',{'text':'Second','italic':true}],
             'chapters':[{'title':'North','image':'test:map.png','body':[{'translate':'river'},'Last']},
                         {'body':'South'}]}
            """);
        var entry = JournalDefinition.CODEC.parse(JsonOps.INSTANCE,source).getOrThrow();
        assertEquals(source,JournalDefinition.CODEC.encodeStart(JsonOps.INSTANCE,entry).getOrThrow());
        var pages = entry.page().pages();
        assertEquals(3,pages.size());
        assertTrue(pages.getFirst().lines().getLast().text().getStyle().isItalic());
        assertEquals("North",pages.get(1).title().getString());
        assertEquals("test:map.png",pages.get(1).image());
        assertEquals("Last",pages.get(1).lines().getLast().text().getString());
        assertEquals("South",pages.getLast().lines().getFirst().text().getString());
        assertEquals(1,recap("simple",0,false,"").page().pages().size());
    }

    @Test void recapRejectsBrokenChaptersAndUnsupportedPerChapterGates() {
        var source = json("{'id':'test:a','kind':'recap','body':'Start'}");
        for (var chapter : List.of("{'body':[]}","{'body':'a','conditions':[]}","{'body':'a','image':'test:not_png'}",
                "{'body':{'content':'unexpected'}}","{'title':'Empty'}","{'body':['ok','']}")) {
            source.add("chapters",JsonParser.parseString("["+chapter+"]"));
            assertTrue(JournalDefinition.CODEC.parse(JsonOps.INSTANCE,source).error().isPresent());
        }
        var chapters=new JsonArray();
        for(int i=0;i<16;i++) chapters.add(json("{'body':'Chapter'}"));
        source.add("chapters",chapters);
        assertTrue(JournalDefinition.CODEC.parse(JsonOps.INSTANCE,source).error().isPresent());
    }

    @Test void personalKnowledgeCannotLeakFromSharedStageOrAnOptionalBranch() {
        var stage = StageDefinition.CODEC.parse(JsonOps.INSTANCE,json("{'id':'test:a','display_name':'River'}")).getOrThrow();
        var registry = WorldAwakenedStageRegistry.from(Map.of(A,stage));
        var main = recap("main", 5, false, gate("stage_unlocked","stage")+","+gate("narrative_completed","narrative"));
        var branch = recap("variant",5,true,gate("player_flag","flag"));
        var other = recap("a",5,true,gate("player_flag","flag"));
        var later = recap("later",9,true,gate("player_flag","flag"));
        var base = recap("base",0,false,"");
        var sorted = List.of(main,branch,base,later,other).stream().sorted(JournalDefinition.ORDER).toList();
        var inbox = new NarrativeInbox(()->{});
        var personal = new JournalDefinition.Knowledge(Set.of(A),registry,Set.of(),inbox,Set.of(A));
        assertEquals(base,JournalDefinition.select(sorted,personal));
        inbox.grant(story(""));
        assertEquals(base,JournalDefinition.select(sorted,personal));
        inbox.advance(A,false);
        assertTrue(new JournalDefinition.Gate("narrative_viewed",A).matches(personal));
        assertEquals(base,JournalDefinition.select(sorted,personal));
        inbox.advance(A,true);
        assertEquals(other,JournalDefinition.select(sorted,personal));
        assertEquals(main,JournalDefinition.select(sorted,new JournalDefinition.Knowledge(Set.of(A),registry,Set.of(),inbox,Set.of())));
        assertEquals(base,JournalDefinition.select(sorted,new JournalDefinition.Knowledge(Set.of(),registry,Set.of(),inbox,Set.of(A))));
        assertEquals(base,JournalDefinition.select(sorted,new JournalDefinition.Knowledge(Set.of(A),registry,Set.of(),new NarrativeInbox(()->{}),Set.of(A))));
        assertTrue(main.missing(Set.of(A),Set.of(),Set.of(),Set.of()).isPresent());
        assertNull(JournalDefinition.select(List.of(),personal));
    }

    @Test void offlineRecipientsRecoverIndependentlyAndDuplicateOrOutOfOrderAcksDoNothing() {
        var data = new WorldAwakenedPlayerProgressionSavedData();
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var definition = story("");
        for (var id : List.of(first,second)) {
            var inbox = data.getOrCreate(id).narratives;
            assertTrue(inbox.grant(definition));
            assertFalse(inbox.grant(definition));
            assertFalse(inbox.advance(A,true));
        }
        var one = data.getOrCreate(first);
        one.discoveries.addAll(List.of(A,B));
        one.readDiscoveries.add(A);
        one.journalFlags.add(B);
        one.narratives.advance(A,false);
        var restored = WorldAwakenedPlayerProgressionSavedData.fromTag(data.toTag());
        var saved = restored.getOrCreate(first);
        assertEquals(Set.of(A,B),saved.discoveries);
        assertEquals(Set.of(A),saved.readDiscoveries);
        assertEquals(Set.of(B),saved.journalFlags);
        assertTrue(restored.getOrCreate(second).discoveries.isEmpty());
        assertEquals(NarrativeInbox.State.PENDING,restored.getOrCreate(second).narratives.state(A));
        assertFalse(saved.narratives.advance(A,false));
        assertTrue(saved.narratives.advance(A,true));
        var replay = WorldAwakenedPlayerProgressionSavedData.fromTag(restored.toTag()).getOrCreate(first).narratives;
        assertTrue(replay.available(Map.of()).isEmpty());
        assertEquals(List.of(definition),replay.available(Map.of(A,definition)));
        assertFalse(replay.grant(definition));
        assertEquals(NarrativeInbox.State.COMPLETED,replay.state(A));
        assertNull(restored.getOrCreate(UUID.randomUUID()).narratives.state(A));
    }

    @Test void priorityAndRepeatOnlyApplyToIndependentDeliveries() {
        var a = story(",'archive':false,'repeat_policy':'repeatable'");
        var b = NarrativeDefinition.parse(json("{'id':'test:b','priority':8,'pages':[{'title':'Test'}]}"));
        var index = Map.of(A,a,B,b);
        var inbox = new NarrativeInbox(()->{});
        inbox.grant(a);
        inbox.grant(b);
        assertEquals(List.of(b,a),inbox.available(index));
        inbox.advance(A,false);
        assertFalse(inbox.grant(a));
        inbox.advance(A,true);
        assertEquals(List.of(b),inbox.available(index));
        assertTrue(inbox.grant(a));
    }

    @Test void previewAndPendingOfferDoNotConsumeAnAutomaticStory() {
        var player = mock(net.minecraft.server.level.ServerPlayer.class);
        var level = mock(net.minecraft.server.level.ServerLevel.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        var definition = story("");
        var state = WorldAwakenedPlayerProgressionSavedData.get(level).getOrCreate(player.getUUID());
        try (var runtime = mockStatic(Narratives.class, CALLS_REAL_METHODS);
             var gates = mockStatic(net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates.class)) {
            gates.when(net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates::modEnabled).thenReturn(true);
            runtime.when(Narratives::definitions).thenReturn(Map.of(A, definition));
            assertFalse(Narratives.preview(player, A)); // no client channel
            assertFalse(Narratives.received(player, A));
            state.narratives.grant(definition);
            assertEquals("", Narratives.status(player,"",0,1).next());
            assertEquals("test:a", Narratives.status(player,"",0,0).next());
            Narratives.request(player,new net.sprocketgames.worldawakened.network.NarrativeRequest("test:a","view",999));
            assertEquals(NarrativeInbox.State.PENDING,state.narratives.state(A));
            assertEquals(1,Narratives.archive(player).size());
            assertFalse(Narratives.preview(player, A));
            assertEquals(NarrativeInbox.State.PENDING,state.narratives.state(A));
        }
    }

    @Test void resetsArePersonalAndIndependentOfReceiptsAndChoices() {
        var player = mock(net.minecraft.server.level.ServerPlayer.class);
        var level = mock(net.minecraft.server.level.ServerLevel.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        var state = WorldAwakenedPlayerProgressionSavedData.get(level).getOrCreate(player.getUUID());
        state.narratives.grant(story(""));
        state.discoveries.add(A);
        state.readDiscoveries.add(A);
        state.chosenAscensionRewards().add(B);
        assertTrue(FieldNotes.flag(player,B));
        assertFalse(FieldNotes.flag(player,B));
        assertTrue(FieldNotes.inspect(player).contains("test:a"));
        assertEquals(1,FieldNotes.reset(player,false));
        assertTrue(state.readDiscoveries.isEmpty());
        assertEquals(1,FieldNotes.reset(player,true));
        assertEquals(0,FieldNotes.reset(player,true));
        assertEquals(Set.of(B),state.chosenAscensionRewards());
        assertEquals(NarrativeInbox.State.PENDING,state.narratives.state(A));
    }

    @Test void combatRequiresMatchingLivingProjectileOwnerOrDirectHit() {
        var source = mock(DamageSource.class);
        var owner = mock(LivingEntity.class);
        var projectile = mock(Projectile.class);
        when(source.getEntity()).thenReturn(owner);
        when(source.getDirectEntity()).thenReturn(owner);
        assertTrue(FieldNotes.attributed(source));
        when(source.getDirectEntity()).thenReturn(projectile);
        assertFalse(FieldNotes.attributed(source));
        when(projectile.getOwner()).thenReturn(owner);
        assertTrue(FieldNotes.attributed(source));
        when(source.getEntity()).thenReturn(null);
        assertFalse(FieldNotes.attributed(source));
    }

    @Test void onlyConfirmedConfiguredMutationsAreRecordedOnce() {
        var tag = new CompoundTag();
        var ids = new ListTag();
        var parts = new ListTag();
        var discoveries = new HashSet<Identifier>();
        for (var id : List.of(A,B,Identifier.parse("test:hidden"))) {
            ids.add(StringTag.valueOf(id.toString()));
            var part = new CompoundTag();
            part.putString("source",id.toString());
            part.putString("type","worldawakened:attribute_modifier");
            part.putString("parameters", "{\"amount\":14}");
            parts.add(part);
        }
        tag.put(WA_MUTATION_IDS,ids);
        assertFalse(FieldNotes.record(tag,Set.of(A,B),discoveries));
        markPipelineProcessed(tag);
        assertFalse(FieldNotes.record(tag,Set.of(A,B),discoveries));
        tag.put(WA_MUTATION_RESOLVED_COMPONENTS,parts);
        assertTrue(FieldNotes.record(tag,Set.of(A,B),discoveries));
        assertEquals(Set.of(A,B),discoveries);
        parts.getCompoundOrEmpty(0).putString("parameters", "{\"amount\":40}");
        assertFalse(FieldNotes.record(tag.copy(),Set.of(A,B),discoveries));
        assertFalse(FieldNotes.record(tag,Set.of(A,B),discoveries));
    }
}
