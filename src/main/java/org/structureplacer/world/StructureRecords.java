package org.structureplacer.world;

import org.jnbt.*;
import org.pepsoft.minecraft.Chunk;
import org.pepsoft.minecraft.DataType;
import org.pepsoft.minecraft.MC118AnvilChunk;
import org.pepsoft.worldpainter.exporting.MinecraftWorld;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.structureplacer.gen.Box;

import java.awt.Rectangle;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Writes down in the chunks that there is a structure, the way Minecraft does. Minecraft only lets wither skeletons,
 * guardians, pillagers and swamp hut witches appear by themselves where it knows of the structure they belong to.
 */
final class StructureRecords {
    private static final Logger logger = LoggerFactory.getLogger(StructureRecords.class);
    /** The version (1.18.2) from which structures are stored with their full name. */
    private static final int DATA_VERSION_FULL_NAMES = 2975;
    /** Minecraft ignores references to structures which start further away than this number of chunks. */
    private static final int MAX_DISTANCE = 8;

    private static Method getTag, setTag;

    private StructureRecords() {
    }

    static void write(String name, List<Box> pieces, int x, int z, Rectangle area, MinecraftWorld world) {
        try {
            final int startX = Math.floorDiv(x, 16), startZ = Math.floorDiv(z, 16);
            if (area.contains(startX << 4, startZ << 4)) {
                Chunk chunk = world.getChunkForEditing(startX, startZ);
                if (chunk instanceof MC118AnvilChunk) {
                    writeStart((MC118AnvilChunk) chunk, name, pieces, startX, startZ);
                }
            }
            Set<Long> done = new HashSet<>();
            for (Box piece: pieces) {
                for (int cx = piece.x1 >> 4; cx <= piece.x2 >> 4; cx++) {
                    for (int cz = piece.z1 >> 4; cz <= piece.z2 >> 4; cz++) {
                        if (area.contains(cx << 4, cz << 4) && (Math.max(Math.abs(cx - startX), Math.abs(cz - startZ)) <= MAX_DISTANCE)
                                && world.isChunkPresent(cx, cz) && done.add(position(cx, cz))) {
                            Chunk chunk = world.getChunkForEditing(cx, cz);
                            if (chunk instanceof MC118AnvilChunk) {
                                writeReference((MC118AnvilChunk) chunk, name, position(startX, startZ));
                            }
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // The structure itself is still fine, so this is no reason to stop
            logger.error("Could not tell Minecraft about structure {} at {},{}", name, x, z, e);
        }
    }

    private static long position(int chunkX, int chunkZ) {
        return (chunkX & 0xFFFFFFFFL) | ((chunkZ & 0xFFFFFFFFL) << 32);
    }

    private static String key(MC118AnvilChunk chunk, String name) {
        // New chunks are written in the format of Minecraft 1.18.0, which Minecraft then upgrades
        Integer version = chunk.getInputDataVersion();
        return ((version != null) && (version >= DATA_VERSION_FULL_NAMES)) ? ("minecraft:" + name) : name;
    }

    private static void writeStart(MC118AnvilChunk chunk, String name, List<Box> pieces, int chunkX, int chunkZ) throws ReflectiveOperationException {
        List<CompoundTag> children = new ArrayList<>();
        for (Box piece: pieces) {
            Map<String, Tag> child = new LinkedHashMap<>();
            // Minecraft only looks at the boxes once the world exists, so the kind of piece does not matter
            child.put("id", new StringTag("id", "minecraft:nebcr"));
            child.put("BB", new IntArrayTag("BB", new int[] {piece.x1, piece.y1, piece.z1, piece.x2, piece.y2, piece.z2}));
            child.put("O", new IntTag("O", 0));
            child.put("GD", new IntTag("GD", 0));
            children.add(new CompoundTag("", child));
        }
        Map<String, Tag> start = new LinkedHashMap<>();
        start.put("id", new StringTag("id", "minecraft:" + name));
        start.put("ChunkX", new IntTag("ChunkX", chunkX));
        start.put("ChunkZ", new IntTag("ChunkZ", chunkZ));
        start.put("references", new IntTag("references", 0));
        start.put("Children", new ListTag<>("Children", CompoundTag.class, children));
        update(chunk, "starts", key(chunk, name), new CompoundTag(key(chunk, name), start));
    }

    private static void writeReference(MC118AnvilChunk chunk, String name, long start) throws ReflectiveOperationException {
        String key = key(chunk, name);
        Tag existing = section(chunk, "References").get(key);
        long[] references = (existing instanceof LongArrayTag) ? ((LongArrayTag) existing).getValue() : new long[0];
        for (long reference: references) {
            if (reference == start) {
                return;
            }
        }
        references = Arrays.copyOf(references, references.length + 1);
        references[references.length - 1] = start;
        update(chunk, "References", key, new LongArrayTag(key, references));
    }

    private static Map<String, Tag> structures(MC118AnvilChunk chunk) throws ReflectiveOperationException {
        initialise();
        Tag tag = (Tag) getTag.invoke(chunk, DataType.REGION, "structures");
        return (tag instanceof CompoundTag) ? new LinkedHashMap<>(((CompoundTag) tag).getValue()) : new LinkedHashMap<>();
    }

    private static Map<String, Tag> section(MC118AnvilChunk chunk, String section) throws ReflectiveOperationException {
        Tag tag = structures(chunk).get(section);
        return (tag instanceof CompoundTag) ? new LinkedHashMap<>(((CompoundTag) tag).getValue()) : new LinkedHashMap<>();
    }

    private static void update(MC118AnvilChunk chunk, String section, String key, Tag value) throws ReflectiveOperationException {
        Map<String, Tag> structures = structures(chunk), entries = section(chunk, section);
        entries.put(key, value);
        structures.put(section, new CompoundTag(section, entries));
        for (String other: new String[] {"starts", "References"}) {
            structures.computeIfAbsent(other, k -> new CompoundTag(k, new HashMap<>()));
        }
        setTag.invoke(chunk, DataType.REGION, "structures", new CompoundTag("structures", structures));
    }

    /** WorldPainter keeps parts of a chunk it does not know, but has no public way to set them. */
    private static synchronized void initialise() throws ReflectiveOperationException {
        if (setTag == null) {
            Class<?> type = MC118AnvilChunk.class;
            while (! type.getSimpleName().equals("AbstractNBTItem")) {
                type = type.getSuperclass();
            }
            getTag = type.getDeclaredMethod("getTag", DataType.class, String.class);
            getTag.setAccessible(true);
            Method method = type.getDeclaredMethod("setTag", DataType.class, String.class, Tag.class);
            method.setAccessible(true);
            setTag = method;
        }
    }
}
