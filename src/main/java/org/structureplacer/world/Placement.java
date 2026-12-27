package org.structureplacer.world;

import org.pepsoft.worldpainter.Dimension;
import org.structureplacer.StructureType;
import org.structureplacer.gen.Blocks;
import org.structureplacer.gen.Box;
import org.structureplacer.mc.MinecraftFiles;

import java.io.Serializable;

/** One structure at one location. Immutable. */
public final class Placement implements Serializable {
    public static final int RANDOM_ROTATION = -1;
    /** The largest distance from its location that any structure reaches. */
    public static final int REACH = 128;

    /** Stored by name, so that worlds stay readable if structures are ever added or reordered. */
    private final String type;
    public final int x, z;
    /** The height of the floor, or null to choose one automatically. */
    public final Integer y;
    /** The number of clockwise quarter turns from facing south, or {@link #RANDOM_ROTATION}. */
    public final int rotation;
    /** Determines the layout. */
    public final long seed;
    /** The range from which to choose the height, if y is null. Null for the usual heights. */
    public final Integer from, to;
    /** Whether the heights are a number of blocks below the surface, rather than a y coordinate. */
    public final boolean relative;

    public Placement(StructureType type, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to) {
        this(type, x, y, z, rotation, seed, from, to, false);
    }

    public Placement(StructureType type, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to, boolean relative) {
        this.type = type.name();
        this.x = x;
        this.y = y;
        this.z = z;
        this.rotation = rotation;
        this.seed = seed;
        this.from = from;
        this.to = to;
        this.relative = relative;
    }

    /** The type of structure, or null if it was made by a newer version of the plugin which has more of them. */
    public StructureType getType() {
        try {
            return StructureType.valueOf(type);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public Placement withY(Integer newY) {
        return new Placement(getType(), x, newY, z, rotation, seed, from, to, relative);
    }

    public Blocks generate(Dimension dimension) {
        return getType().generate(new DimensionTerrain(dimension, x, z), MinecraftFiles.get(), x, y, z, rotation, seed, from, to, relative);
    }

    /** Generate it to find out its outline, for the map. */
    public Outline outline(Dimension dimension) {
        Blocks blocks = generate(dimension);
        int[] rectangles = new int[blocks.outline.size() * 4];
        int i = 0;
        for (Box box: blocks.outline) {
            rectangles[i++] = box.x1;
            rectangles[i++] = box.z1;
            rectangles[i++] = box.x2;
            rectangles[i++] = box.z2;
        }
        return new Outline(rectangles, blocks.floorY);
    }

    public static final class Outline implements Serializable {
        final int[] rectangles;
        public final int floorY;

        Outline(int[] rectangles, int floorY) {
            this.rectangles = rectangles;
            this.floorY = floorY;
        }

        public boolean contains(int x, int z) {
            for (int i = 0; i < rectangles.length; i += 4) {
                if ((x >= rectangles[i]) && (z >= rectangles[i + 1]) && (x <= rectangles[i + 2]) && (z <= rectangles[i + 3])) {
                    return true;
                }
            }
            return false;
        }

        private static final long serialVersionUID = 1L;
    }

    private static final long serialVersionUID = 1L;
}
