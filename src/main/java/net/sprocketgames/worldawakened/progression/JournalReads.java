package net.sprocketgames.worldawakened.progression;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;

/** A read receipt belongs to one player, one progression owner and one unlock of a stage. */
final class JournalReads {
    private final Map<String, Map<Identifier, Long>> receipts = new HashMap<>();

    Map<Identifier, Long> unread(String owner, Map<Identifier, Long> visible, Runnable dirty) {
        var read = receipts.get(owner);
        if (read == null) {
            // First contact, including upgraded worlds and joining an established team.
            receipts.put(owner, new HashMap<>(visible));
            dirty.run();
            return new HashMap<>();
        }
        if (read.keySet().retainAll(visible.keySet())) dirty.run();
        Map<Identifier, Long> result = new HashMap<>();
        for (var entry : visible.entrySet()) {
            if (!Objects.equals(entry.getValue(), read.get(entry.getKey()))) result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    boolean known(String owner) { return receipts.containsKey(owner); }

    void unlocked(String owner, Identifier id, Runnable dirty) {
        var read = receipts.get(owner);
        if (read != null && read.remove(id) != null) dirty.run();
    }

    void acknowledge(String owner, Map<Identifier, Long> shown, Map<Identifier, Long> visible, Runnable dirty) {
        var read = receipts.get(owner);
        if (read == null) return;
        shown.forEach((id, time) -> {
            if (time.equals(visible.get(id)) && !time.equals(read.put(id, time))) dirty.run();
        });
    }

    void load(CompoundTag tag) {
        receipts.clear();
        for (var item : tag.getListOrEmpty("journal_reads")) {
            if (item instanceof CompoundTag entry) {
                String owner = entry.getStringOr("owner", "");
                if (!owner.isBlank()) receipts.put(owner, WorldAwakenedProgressionNbt.readStageLongMap(entry, "read"));
            }
        }
    }

    void save(CompoundTag tag) {
        ListTag list = new ListTag();
        receipts.forEach((owner, read) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("owner", owner);
            WorldAwakenedProgressionNbt.writeStageLongMap(entry, "read", read);
            list.add(entry);
        });
        tag.put("journal_reads", list);
    }
}
