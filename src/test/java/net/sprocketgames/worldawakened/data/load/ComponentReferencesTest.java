package net.sprocketgames.worldawakened.data.load;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class ComponentReferencesTest {
    @Test
    void resolvesPendingSummonTagsBeforeStaticRegistryBinding() {
        var context = mock(ICondition.IContext.class);
        TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, Identifier.parse("test:helpers"));
        var params = new JsonObject();
        params.addProperty("entity_tag", "#test:helpers");
        var errors = new ArrayList<String>();
        var type = Identifier.parse("worldawakened:death_spawn");
        doReturn(List.of(mock(Holder.class))).when(context).getTag(tag);
        ComponentReferences.check(context, type, params, errors::add);
        assertTrue(errors.isEmpty());
        doReturn(List.of()).when(context).getTag(tag);
        ComponentReferences.check(context, type, params, errors::add);
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("test:helpers"));
        verify(context, never()).registries();
    }

    @Test
    void rejectsEmptyDamageTagBeforeEnablingResistance() {
        var params = new JsonObject();
        params.addProperty("damage_type", "#test:missing");
        var errors = new ArrayList<String>();
        ComponentReferences.check(mock(ICondition.IContext.class),
                Identifier.parse("worldawakened:damage_type_resistance"), params, errors::add);
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("#test:missing"));
    }
}
