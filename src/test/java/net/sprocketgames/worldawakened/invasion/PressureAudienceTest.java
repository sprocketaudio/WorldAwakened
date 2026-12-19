package net.sprocketgames.worldawakened.invasion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.sprocketgames.worldawakened.data.definition.InvasionProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.InvasionTriggerMode;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData;
import org.junit.jupiter.api.Test;

class PressureAudienceTest {
    @Test void onePlayerMustMeetEveryGateAndOnlyWhilePresent() {
        ServerLevel level = mock(ServerLevel.class);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        var server = mock(net.minecraft.server.MinecraftServer.class);
        when(server.overworld()).thenReturn(level);
        when(level.getServer()).thenReturn(server);
        when(server.getPlayerCount()).thenReturn(2);
        when(server.getAllLevels()).thenReturn(List.of(level));
        when(level.getRespawnData()).thenReturn(net.minecraft.world.level.storage.LevelData.RespawnData.DEFAULT);
        var biome = net.minecraft.core.Holder.direct(mock(net.minecraft.world.level.biome.Biome.class));
        when(level.getBiome(net.minecraft.core.BlockPos.ZERO)).thenReturn(biome);
        ServerPlayer a = mock(ServerPlayer.class), b = mock(ServerPlayer.class);
        when(level.players()).thenReturn(List.of(a,b));
        when(a.isAlive()).thenReturn(true);
        when(b.isAlive()).thenReturn(true);
        when(a.level()).thenReturn(level);
        when(b.level()).thenReturn(level);
        var stages = mock(WorldAwakenedStageService.class);
        when(stages.stageRegistry()).thenReturn(WorldAwakenedStageRegistry.empty());
        var first = Identifier.parse("test:first");
        var second = Identifier.parse("test:second");
        when(stages.getActiveStages(level, a)).thenReturn(Set.of(first));
        when(stages.getActiveStages(level, b)).thenReturn(Set.of(second));
        var id = Identifier.parse("test:night");
        var profile = new InvasionProfileDefinition(1, id, new JsonPrimitive("Night"), true, InvasionTriggerMode.RANDOM_PERIODIC,
                List.of(JsonParser.parseString("""
                        {"type":"worldawakened:stage_unlocked","parameters":{"stage":"test:second"}}
                        """), JsonParser.parseString("""
                        {"type":"worldawakened:time_of_day_range","parameters":{"min":13000,"max":23000}}
                        """)), Optional.of(JsonParser.parseString("""
                        {"all_of":["test:first"]}
                        """)), List.of(Level.OVERWORLD.identifier()), List.of(), 1, Optional.empty(), Optional.of(10),
                90, 1.5, Optional.empty(), new InvasionProfileDefinition.Options(List.of("night"), Optional.empty()));
        var packs = mock(WorldAwakenedDatapackService.class);
        var snapshot = mock(WorldAwakenedDatapackSnapshot.class);
        var data = mock(WorldAwakenedCompiledData.class);
        when(packs.currentSnapshot()).thenReturn(snapshot);
        when(snapshot.generation()).thenReturn(1L);
        when(snapshot.data()).thenReturn(data);
        when(data.invasionProfiles()).thenReturn(Map.of(id, profile));
        var events = new WorldAwakenedInvasionService(packs, stages);
        var state = WorldAwakenedWorldProgressionSavedData.get(level);
        when(level.getOverworldClockTime()).thenReturn(18000L);
        events.onLevelTick(level);
        assertFalse(state.invasionActive(), "Two players cannot combine partial gates");
        when(stages.getActiveStages(level,a)).thenReturn(Set.of(first,second));
        when(level.getOverworldClockTime()).thenReturn(6000L);
        events.onLevelTick(level);
        assertFalse(state.invasionActive(), "A night event cannot start by day");
        when(level.getOverworldClockTime()).thenReturn(13000L);
        events.onLevelTick(level);
        assertTrue(state.invasionActive(), "A qualified player's own active stages must schedule the event");
        assertEquals("minecraft:overworld",state.activeInvasionDimension());
        assertTrue(events.playerContext(level,a).warningActive());
        assertFalse(events.gameplayContext(level,a).invasionActive());
        assertTrue(events.gameplayContext(level,a).tags().isEmpty());
        state.setActiveInvasionWarningUntilMillis(0);
        assertEquals(1.5, events.gameplayContext(level,a).pressureModifier());
        assertFalse(events.gameplayContext(level,b).invasionActive());
        state.setActiveInvasionDimension("minecraft:the_nether");
        assertFalse(events.playerContext(level,a).invasionActive());
        state.setActiveInvasionDimension("minecraft:overworld");
        when(a.isSpectator()).thenReturn(true);
        assertFalse(events.gameplayContext(level,a).invasionActive());
        when(a.isSpectator()).thenReturn(false);
        state.setActiveInvasionEndsAtMillis(1);
        assertFalse(events.gameplayContext(level,a).invasionActive());
        state.clearActiveInvasionState();
        assertEquals("",state.activeInvasionDimension());
    }
}
