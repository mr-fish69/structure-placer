package org.structureplacer.world;

import org.structureplacer.StructureType;

import java.io.Serializable;
import java.util.*;
import java.util.function.BiPredicate;

/** Which structures to scatter over a painted area, and how. Immutable. */
public final class RandomStructuresSettings implements Serializable {
    /** Keep structures at least this far from the edge of their cell, so their marks are never cut off. */
    private static final int MARGIN = 5;

    /** The structures to choose from, by name, with how often each should be chosen relative to the others. */
    private final LinkedHashMap<String, Integer> weights = new LinkedHashMap<>();
    /** The average distance between structures. */
    public final int spacing;
    /** The chance in percent that there is a structure at each spot. */
    public final int chance;
    public final Integer from, to;
    /** Whether from and to are a number of blocks below the surface, rather than y coordinates. */
    public final boolean relative;
    public final int rotation;
    public final long seed;

    public RandomStructuresSettings(Map<StructureType, Integer> weights, int spacing, int chance, Integer from, Integer to, boolean relative, int rotation, long seed) {
        weights.forEach((type, weight) -> {
            if (weight > 0) {
                this.weights.put(type.name(), weight);
            }
        });
        this.spacing = Math.max(spacing, 2 * MARGIN + 2);
        this.chance = chance;
        this.from = from;
        this.to = to;
        this.relative = relative;
        this.rotation = rotation;
        this.seed = seed;
    }

    public Map<StructureType, Integer> getWeights() {
        Map<StructureType, Integer> result = new EnumMap<>(StructureType.class);
        weights.forEach((name, weight) -> {
            for (StructureType type: StructureType.values()) {
                if (type.name().equals(name)) {
                    result.put(type, weight);
                }
            }
        });
        return result;
    }

    static long mix(long seed, int x, int z) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    /**
     * The structure in one cell of the grid, or null if there is none. This only depends on the settings, so structures
     * stay where they are when more is painted.
     */
    public Placement inCell(int cellX, int cellZ, Map<StructureType, Integer> types) {
        Random random = new Random(mix(seed, cellX, cellZ));
        int range = spacing - 2 * MARGIN;
        int x = cellX * spacing + MARGIN + random.nextInt(range), z = cellZ * spacing + MARGIN + random.nextInt(range);
        if ((random.nextInt(100) >= chance) || types.isEmpty()) {
            return null;
        }
        int total = 0;
        for (int weight: types.values()) {
            total += weight;
        }
        int roll = random.nextInt(total);
        for (Map.Entry<StructureType, Integer> entry: types.entrySet()) {
            roll -= entry.getValue();
            if (roll < 0) {
                return new Placement(entry.getKey(), x, null, z, rotation, random.nextInt(1_000_000), from, to, relative);
            }
        }
        return null;
    }

    public List<Placement> inArea(int x1, int z1, int x2, int z2, BiPredicate<Integer, Integer> painted) {
        List<Placement> result = new ArrayList<>();
        Map<StructureType, Integer> types = getWeights();
        for (int cx = Math.floorDiv(x1, spacing); cx <= Math.floorDiv(x2, spacing); cx++) {
            for (int cz = Math.floorDiv(z1, spacing); cz <= Math.floorDiv(z2, spacing); cz++) {
                Placement placement = inCell(cx, cz, types);
                if ((placement != null) && painted.test(placement.x, placement.z)) {
                    result.add(placement);
                }
            }
        }
        return result;
    }

    private static final long serialVersionUID = 1L;
}
