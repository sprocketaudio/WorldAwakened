package net.sprocketgames.worldawakened.progression;

import static net.sprocketgames.worldawakened.SavedDataTestSupport.roundTrip;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.Identifier;

class WorldAwakenedTeamProgressionSavedDataTest {
    @Test
    void teamPhaseStatePersistsIndependentlyOfPlayerAscensionData() {
        WorldAwakenedTeamProgressionSavedData data = new WorldAwakenedTeamProgressionSavedData();
        data.getOrCreate("ftb:alpha").unlockedStages().add(Identifier.withDefaultNamespace("the_nether"));
        data.getOrCreate("ftb:alpha").markDirty();

        WorldAwakenedTeamProgressionSavedData restored = roundTrip(WorldAwakenedTeamProgressionSavedData.TYPE, data);
        assertTrue(restored.hasHistory());
        assertTrue(restored.getOrCreate("ftb:alpha").unlockedStages()
                .contains(Identifier.withDefaultNamespace("the_nether")));
    }
}
