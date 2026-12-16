package net.sprocketgames.worldawakened.progression;

import static net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import com.mojang.datafixers.DataFixer;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionOfferRuntime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AscensionDrawStorageTest {
    @Test void coldReaderSeesIdentityBeforeAutosaveOrShutdown(@TempDir Path folder) {
        var server = mock(MinecraftServer.class);
        var overworld = mock(ServerLevel.class);
        var nether = mock(ServerLevel.class);
        when(server.overworld()).thenReturn(overworld);
        when(nether.getServer()).thenReturn(server);
        var registries = HolderLookup.Provider.create(Stream.empty());
        var fixer = mock(DataFixer.class);
        try (var storage = spy(new SavedDataStorage(folder, fixer, registries))) {
            when(overworld.getDataStorage()).thenReturn(storage);
            var id = ascensionDrawId(nether);
            assertEquals(id, ascensionDrawId(overworld));
            verify(storage, times(1)).saveAndJoin();
            // Open an independent cache while the original storage is still live.
            try (var cold = spy(new SavedDataStorage(folder, fixer, registries))) {
                when(overworld.getDataStorage()).thenReturn(cold);
                assertNotNull(cold.get(TYPE));
                assertEquals(id, ascensionDrawId(nether));
                verify(cold, never()).saveAndJoin();
            }
        }
    }

    @Test void oldProgressGetsAnIdentityOnce() {
        var original = new WorldAwakenedWorldProgressionSavedData();
        original.unlockedStages().add(Identifier.parse("test:stage"));
        var legacy = original.toTag();
        legacy.remove(KEY_DRAW_ID);
        var migrated = fromTag(legacy);
        assertTrue(migrated.isDirty());
        var saved = migrated.toTag();
        var restored = fromTag(saved);
        assertEquals(saved, restored.toTag());
        assertEquals(original.unlockedStages(),restored.unlockedStages());
        assertFalse(restored.isDirty());
        UUID.fromString(saved.getString(KEY_DRAW_ID).orElseThrow());
    }

    @Test void existingHandsChoicesAndForfeitsSurviveMigration() {
        var players = new WorldAwakenedPlayerProgressionSavedData();
        var user = new UUID(5,6);
        var state = players.getOrCreate(user);
        var a = Identifier.parse("test:a");
        var b = Identifier.parse("test:b");
        var open = new WorldAwakenedAscensionOfferRuntime("wao_abcdefgh",a,"one",10L,
                List.of(b,a),Optional.empty(),OptionalLong.empty());
        var done = new WorldAwakenedAscensionOfferRuntime("wao_ijklmnop",b,"two",20L,
                List.of(a,b),Optional.of(a),OptionalLong.of(30L));
        state.pendingAscensionOfferInstances().put(open.instanceId(),open);
        state.resolvedAscensionOfferInstances().put(done.instanceId(),done);
        state.forfeitedAscensionRewardsByOffer().put(done.instanceId(),Set.of(b));
        var saved = players.toTag();
        var legacy = new WorldAwakenedWorldProgressionSavedData().toTag();
        legacy.remove(KEY_DRAW_ID);
        var storage = mock(SavedDataStorage.class);
        var level = mock(ServerLevel.class);
        when(level.getDataStorage()).thenReturn(storage);
        when(storage.computeIfAbsent(TYPE)).thenReturn(fromTag(legacy));
        assertEquals(ascensionDrawId(level), ascensionDrawId(level));
        verify(storage, times(1)).saveAndJoin();
        var after = WorldAwakenedPlayerProgressionSavedData.fromTag(saved).getOrCreate(user);
        assertEquals(open,after.pendingAscensionOfferInstances().get(open.instanceId()));
        assertEquals(done,after.resolvedAscensionOfferInstances().get(done.instanceId()));
        assertEquals(Set.of(a),after.chosenAscensionRewards());
        assertEquals(Set.of(b),after.forfeitedAscensionRewards());
    }
}
