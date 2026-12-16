package net.sprocketgames.worldawakened.narrative;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;

/** Stored under a player's UUID even if progression belongs to a team. */
public final class NarrativeInbox {
    public enum State { PENDING, VIEWED, COMPLETED }
    private final Map<Identifier,State> entries = new LinkedHashMap<>();
    private final Runnable dirty;

    public NarrativeInbox(Runnable dirty) { this.dirty=dirty; }
    public State state(Identifier id) { return entries.get(id); }

    public boolean grant(NarrativeDefinition story) {
        State old = state(story.id());
        if (!story.enabled() || (old != null && (old != State.COMPLETED || !story.repeatable()))) return false;
        entries.put(story.id(),State.PENDING);
        dirty.run();
        return true;
    }

    public boolean advance(Identifier id, boolean complete) {
        State from = complete ? State.VIEWED : State.PENDING;
        if (!entries.replace(id,from,complete ? State.COMPLETED : State.VIEWED)) return false;
        dirty.run();
        return true;
    }

    public List<NarrativeDefinition> available(Map<Identifier,NarrativeDefinition> definitions) {
        return entries.keySet().stream().map(definitions::get).filter(Objects::nonNull)
                .filter(n -> n.enabled() && (state(n.id()) != State.COMPLETED || n.archive()))
                .sorted(Comparator.comparing((NarrativeDefinition n)->state(n.id())==State.COMPLETED)
                        .thenComparing(Comparator.comparingInt(NarrativeDefinition::priority).reversed())
                        .thenComparing(n -> n.id().toString())).toList();
    }

    public void save(CompoundTag tag) {
        ListTag items = new ListTag();
        entries.forEach((id,state)->{
            CompoundTag item = new CompoundTag();
            item.putString("id",id.toString());
            item.putString("state",state.name());
            items.add(item);
        });
        tag.put("narratives",items);
    }

    public void load(CompoundTag tag) {
        entries.clear();
        for (var item:tag.getListOrEmpty("narratives")) if (item instanceof CompoundTag data) {
            var id = Identifier.tryParse(data.getStringOr("id",""));
            if (id == null) continue;
            try { entries.put(id,State.valueOf(data.getStringOr("state","PENDING"))); }
            catch (IllegalArgumentException ex) { entries.put(id, State.PENDING); }
        }
    }
}
