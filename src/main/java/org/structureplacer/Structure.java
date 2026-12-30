package org.structureplacer;

import org.structureplacer.gen.Blocks;
import org.structureplacer.gen.Terrain;

/** A structure which can be placed: one of Minecraft's own, or one from a mod or datapack. */
public interface Structure {
    /** The id with which this is stored in the user's worlds. */
    String getId();

    String getDisplayName();

    StructureType.Group getGroup();

    /** The name of the mod or datapack this is from, or null if it is one of Minecraft's own. */
    String getSource();

    int getColour();

    /** Roughly how large it can get, for advice about spacing. */
    int getSize();

    /** The largest distance from its location that any part of it can reach. */
    default int getReach() {
        return 128;
    }

    /** Whether a random height range means anything for this structure. */
    boolean hasHeightRange();

    /** Why this can't be placed at the moment, or null if it can. */
    String getProblem();

    /** Something the user should know about the result, or null. */
    default String getRemark() {
        return null;
    }

    default boolean isAvailable() {
        return getProblem() == null;
    }

    /**
     * Generate the structure.
     *
     * @param y        The height of the floor, or null to choose one.
     * @param from     The lowest height to choose, or null for the usual heights. The same goes for {@code to}.
     * @param relative Whether the heights are given as a number of blocks below the surface.
     * @param rotation The number of clockwise quarter turns, or -1 for a random one.
     */
    Blocks generate(Terrain terrain, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to, boolean relative);
}
