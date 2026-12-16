package net.sprocketgames.worldawakened.progression;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.WorldAwakenedNbt;

final class WorldAwakenedProgressionNbt {
    private WorldAwakenedProgressionNbt() {
    }

    static Set<Identifier> readIdentifierSet(CompoundTag tag, String key) {
        Set<Identifier> values = new LinkedHashSet<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag entry : entries) {
            WorldAwakenedNbt.readIdentifier(entry).ifPresent(values::add);
        }
        return values;
    }

    static void writeIdentifierSet(CompoundTag tag, String key, Set<Identifier> values) {
        ListTag entries = new ListTag();
        values.stream()
                .map(Identifier::toString)
                .sorted()
                .forEach(id -> entries.add(StringTag.valueOf(id)));
        tag.put(key, entries);
    }

    static Set<String> readStringSet(CompoundTag tag, String key) {
        Set<String> values = new LinkedHashSet<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag entry : entries) {
            String value = entry.asString().orElse("");
            if (!value.isBlank()) {
                values.add(value);
            }
        }
        return values;
    }

    static void writeStringSet(CompoundTag tag, String key, Set<String> values) {
        ListTag entries = new ListTag();
        values.stream()
                .filter(value -> value != null && !value.isBlank())
                .sorted()
                .forEach(value -> entries.add(StringTag.valueOf(value)));
        tag.put(key, entries);
    }

    static Map<Identifier, Long> readStageLongMap(CompoundTag tag, String key) {
        Map<Identifier, Long> values = new LinkedHashMap<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag rawEntry : entries) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            Identifier stageId = WorldAwakenedNbt.readIdentifier(entry.get("id")).orElse(null);
            if (stageId != null) {
                values.put(stageId, entry.getLongOr("value", 0L));
            }
        }
        return values;
    }

    static void writeStageLongMap(CompoundTag tag, String key, Map<Identifier, Long> values) {
        ListTag entries = new ListTag();
        values.entrySet().stream()
                .sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .forEach(entry -> {
                    CompoundTag valueTag = new CompoundTag();
                    valueTag.putString("id", entry.getKey().toString());
                    valueTag.putLong("value", entry.getValue());
                    entries.add(valueTag);
                });
        tag.put(key, entries);
    }

    static Map<Identifier, String> readStageStringMap(CompoundTag tag, String key) {
        Map<Identifier, String> values = new LinkedHashMap<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag rawEntry : entries) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            Identifier stageId = WorldAwakenedNbt.readIdentifier(entry.get("id")).orElse(null);
            if (stageId != null) {
                values.put(stageId, entry.getStringOr("value", ""));
            }
        }
        return values;
    }

    static void writeStageStringMap(CompoundTag tag, String key, Map<Identifier, String> values) {
        ListTag entries = new ListTag();
        values.entrySet().stream()
                .sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .forEach(entry -> {
                    CompoundTag valueTag = new CompoundTag();
                    valueTag.putString("id", entry.getKey().toString());
                    valueTag.putString("value", entry.getValue());
                    entries.add(valueTag);
                });
        tag.put(key, entries);
    }

    static Map<String, Identifier> readStringStageMap(CompoundTag tag, String key) {
        Map<String, Identifier> values = new LinkedHashMap<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag rawEntry : entries) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            String mapKey = entry.getStringOr("key", "");
            if (mapKey.isBlank()) {
                continue;
            }
            Identifier stageId = WorldAwakenedNbt.readIdentifier(entry.get("value")).orElse(null);
            if (stageId != null) {
                values.put(mapKey, stageId);
            }
        }
        return values;
    }

    static void writeStringStageMap(CompoundTag tag, String key, Map<String, Identifier> values) {
        ListTag entries = new ListTag();
        values.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    CompoundTag valueTag = new CompoundTag();
                    valueTag.putString("key", entry.getKey());
                    valueTag.putString("value", entry.getValue().toString());
                    entries.add(valueTag);
                });
        tag.put(key, entries);
    }

    static Map<String, Long> readStringLongMap(CompoundTag tag, String key) {
        Map<String, Long> values = new LinkedHashMap<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag rawEntry : entries) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            String mapKey = entry.getStringOr("key", "");
            if (!mapKey.isBlank()) {
                values.put(mapKey, entry.getLongOr("value", 0L));
            }
        }
        return values;
    }

    static void writeStringLongMap(CompoundTag tag, String key, Map<String, Long> values) {
        ListTag entries = new ListTag();
        values.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    CompoundTag valueTag = new CompoundTag();
                    valueTag.putString("key", entry.getKey());
                    valueTag.putLong("value", entry.getValue());
                    entries.add(valueTag);
                });
        tag.put(key, entries);
    }

    static Map<String, Double> readStringDoubleMap(CompoundTag tag, String key) {
        Map<String, Double> values = new LinkedHashMap<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag rawEntry : entries) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            String mapKey = entry.getStringOr("key", "");
            if (!mapKey.isBlank()) {
                values.put(mapKey, entry.getDoubleOr("value", 0.0D));
            }
        }
        return values;
    }

    static Map<String, Integer> readStringIntMap(CompoundTag tag, String key) {
        Map<String, Integer> values = new LinkedHashMap<>();
        ListTag entries = tag.getListOrEmpty(key);
        for (Tag rawEntry : entries) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            String mapKey = entry.getStringOr("key", "");
            if (!mapKey.isBlank()) {
                values.put(mapKey, entry.getIntOr("value", 0));
            }
        }
        return values;
    }

    static void writeStringDoubleMap(CompoundTag tag, String key, Map<String, Double> values) {
        ListTag entries = new ListTag();
        values.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    CompoundTag valueTag = new CompoundTag();
                    valueTag.putString("key", entry.getKey());
                    valueTag.putDouble("value", entry.getValue());
                    entries.add(valueTag);
                });
        tag.put(key, entries);
    }

    static void writeStringIntMap(CompoundTag tag, String key, Map<String, Integer> values) {
        ListTag entries = new ListTag();
        values.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    CompoundTag valueTag = new CompoundTag();
                    valueTag.putString("key", entry.getKey());
                    valueTag.putInt("value", entry.getValue());
                    entries.add(valueTag);
                });
        tag.put(key, entries);
    }
}

