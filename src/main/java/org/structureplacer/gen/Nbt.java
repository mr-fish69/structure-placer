package org.structureplacer.gen;

import org.jnbt.*;

import java.util.*;

/** Small helpers for building and reading NBT. */
public final class Nbt {
    private Nbt() {
    }

    /** Create a compound from alternating keys and values (String, Integer, Short, Byte, Float, Double, Long or Map). */
    public static Map<String, Tag> map(Object... entries) {
        Map<String, Tag> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((String) entries[i], tag((String) entries[i], entries[i + 1]));
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private static Tag tag(String name, Object value) {
        if (value instanceof Tag) {
            return (Tag) value;
        } else if (value instanceof String) {
            return new StringTag(name, (String) value);
        } else if (value instanceof Integer) {
            return new IntTag(name, (Integer) value);
        } else if (value instanceof Short) {
            return new ShortTag(name, (Short) value);
        } else if (value instanceof Byte) {
            return new ByteTag(name, (Byte) value);
        } else if (value instanceof Map) {
            return new CompoundTag(name, (Map<String, Tag>) value);
        } else {
            throw new IllegalArgumentException("Unsupported NBT value " + value);
        }
    }

    public static Map<String, Tag> lootChest(String table) {
        return map("id", "minecraft:chest", "LootTable", "minecraft:chests/" + table);
    }

    public static Map<String, Tag> spawner(String entity) {
        // The entity id is included in both the modern (1.18+) and the older place, so this works in either
        return map("id", "minecraft:mob_spawner", "Delay", (short) 20, "MinSpawnDelay", (short) 200, "MaxSpawnDelay", (short) 800,
                "SpawnCount", (short) 4, "MaxNearbyEntities", (short) 6, "RequiredPlayerRange", (short) 16, "SpawnRange", (short) 4,
                "SpawnData", map("id", "minecraft:" + entity, "entity", map("id", "minecraft:" + entity)));
    }

    public static Map<String, Tag> compound(Map<String, Tag> parent, String key) {
        Tag tag = (parent != null) ? parent.get(key) : null;
        return (tag instanceof CompoundTag) ? ((CompoundTag) tag).getValue() : null;
    }

    public static String string(Map<String, Tag> parent, String key, String defaultValue) {
        Tag tag = (parent != null) ? parent.get(key) : null;
        return (tag instanceof StringTag) ? ((StringTag) tag).getValue() : defaultValue;
    }

    public static int integer(Map<String, Tag> parent, String key, int defaultValue) {
        Tag tag = (parent != null) ? parent.get(key) : null;
        return (tag != null) ? number(tag).intValue() : defaultValue;
    }

    public static Number number(Tag tag) {
        if (tag instanceof IntTag) {
            return ((IntTag) tag).getValue();
        } else if (tag instanceof DoubleTag) {
            return ((DoubleTag) tag).getValue();
        } else if (tag instanceof FloatTag) {
            return ((FloatTag) tag).getValue();
        } else if (tag instanceof ByteTag) {
            return ((ByteTag) tag).getValue();
        } else if (tag instanceof ShortTag) {
            return ((ShortTag) tag).getValue();
        } else if (tag instanceof LongTag) {
            return ((LongTag) tag).getValue();
        }
        return 0;
    }

    @SuppressWarnings("unchecked")
    public static List<Tag> list(Map<String, Tag> parent, String key) {
        Tag tag = (parent != null) ? parent.get(key) : null;
        return (tag instanceof ListTag) ? (List<Tag>) (List<?>) ((ListTag<?>) tag).getValue() : Collections.emptyList();
    }
}
