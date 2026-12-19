package net.sprocketgames.worldawakened.invasion;

import com.google.gson.JsonParser;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EncounterPlanTest {
    @Test void stagesChooseLastUnlockedWaveWithoutChangingDefinitionIdentity() {
        var plan=EncounterPlan.compile(JsonParser.parseString("""
                {"pool":[{"entity":"minecraft:zombie","weight":3}],"count":2,"max_total":12,
                 "stage_overrides":[{"stage":"test:middle","count":4},
                                    {"stage":"test:late","count":8}]}
                """),100);
        assertEquals(2,plan.resolve(Set.of()).waves().getFirst().count());
        assertEquals(4,plan.resolve(Set.of(Identifier.parse("test:middle"))).waves().getFirst().count());
        assertEquals(8,plan.resolve(Set.of(Identifier.parse("test:middle"),Identifier.parse("test:late"))).waves().getFirst().count());
    }
    @Test void boundedConfigurationRejectsImpossibleWaves() {
        assertThrows(IllegalArgumentException.class,()->EncounterPlan.compile(JsonParser.parseString("""
                {"pool":[{"entity":"minecraft:zombie"}],"count":99,"max_total":2}
                """),100));
        assertThrows(IllegalArgumentException.class,()->EncounterPlan.compile(JsonParser.parseString("""
                {"pool":[{"entity":"minecraft:zombie"}],"stage_overrides":[{"stage":"test:a","count":3},{"stage":"test:a","count":4}]}
                """),100));
    }
}
