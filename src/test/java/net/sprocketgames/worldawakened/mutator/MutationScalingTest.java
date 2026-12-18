package net.sprocketgames.worldawakened.mutator;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.sprocketgames.worldawakened.mutator.component.MutationScaling;
import net.sprocketgames.worldawakened.mutator.component.WorldAwakenedMutationComponentRegistry;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MutationScalingTest {
    @Test void nearestEligiblePlayerSuppliesStagesAndLastMatchingRowWins() {
        var level = mock(ServerLevel.class);
        var near = mock(ServerPlayer.class);
        var far = mock(ServerPlayer.class);
        when(level.players()).thenReturn(List.of(far, near));
        when(near.isAlive()).thenReturn(true);
        when(far.isAlive()).thenReturn(true);
        when(near.distanceToSqr(.5,.5,.5)).thenReturn(1D);
        when(far.distanceToSqr(.5,.5,.5)).thenReturn(9D);
        var a = Identifier.parse("test:a");
        var b = Identifier.parse("test:b");
        var stages = java.util.Map.of(near, Set.of(b,a), far, Set.of(a));
        var rows = List.of(new MutationScaling.Variant<>(a, 4), new MutationScaling.Variant<>(b, 10));
        assertEquals(1, MutationScaling.resolve(1, rows, id -> false));
        for (var expected : List.of(near, far)) {
            var player = WorldAwakenedMutatorService.resolveSpawnAttributedPlayer(level, BlockPos.ZERO).orElseThrow();
            assertSame(expected, player);
            assertEquals(expected == near ? 10 : 4, MutationScaling.resolve(1, rows, stages.get(player)::contains));
            when(near.isSpectator()).thenReturn(true);
        }
    }

    @Test void highestAndAdditiveGroupsAreIndependent() {
        var instance = new AttributeInstance(Attributes.ATTACK_DAMAGE, ignored -> {});
        instance.setBaseValue(1);
        var p = new com.google.gson.JsonObject();
        for (String id : List.of("a", "b"))
            WorldAwakenedMutatorService.install(instance, Identifier.parse("test:" + id), p, 20, Operation.ADD_VALUE);
        assertEquals(41, instance.getValue());
        p.addProperty("stacking","highest");
        for (int amount : new int[]{10,20,20,5})
            WorldAwakenedMutatorService.install(instance, Identifier.parse("test:x" + amount), p, amount, Operation.ADD_VALUE);
        assertEquals(61, instance.getValue());
    }

    @Test void invalidRowsAndUnregisteredAttributesFailValidation() {
        var validator = WorldAwakenedMutationComponentRegistry.lookup(Identifier.parse("worldawakened:attribute_modifier"))
                .orElseThrow().parameterValidator();
        var p = JsonParser.parseString("""
                {"attribute":"minecraft:armor","amount":1,"stage_overrides":[{"stage":"test:a","amount":2}]}
                """).getAsJsonObject();
        assertTrue(validator.validate(p).isEmpty());
        var rows = p.getAsJsonArray("stage_overrides");
        rows.add(rows.get(0).deepCopy());
        assertTrue(validator.validate(p).isPresent());
        rows.remove(1);
        rows.get(0).getAsJsonObject().addProperty("amount", Double.NaN);
        assertTrue(validator.validate(p).isPresent());
        p.remove("stage_overrides");
        p.addProperty("attribute","missing:unknown");
        assertTrue(validator.validate(p).isPresent());
    }
}
