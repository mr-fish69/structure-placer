package org.structureplacer.gen;

/** The shape of the land a structure is being placed on. */
public interface Terrain {
    /** The y of the highest solid block of a column. */
    int ground(int x, int z);

    /** The y of the highest fluid block of a column. Lower than or equal to the ground if there is no fluid. */
    int fluid(int x, int z);

    int minY();

    int maxY();

    /** The highest solid or fluid block. */
    default int surface(int x, int z) {
        return Math.max(ground(x, z), fluid(x, z));
    }

    default int lowestGround(int x1, int z1, int x2, int z2) {
        int lowest = Integer.MAX_VALUE;
        for (int x = x1; ; x = Math.min(x + 4, x2)) {
            for (int z = z1; ; z = Math.min(z + 4, z2)) {
                lowest = Math.min(lowest, ground(x, z));
                if (z == z2) {
                    break;
                }
            }
            if (x == x2) {
                break;
            }
        }
        return lowest;
    }

    default int averageGround(int x1, int z1, int x2, int z2) {
        long total = 0;
        int count = 0;
        for (int x = x1; x <= x2; x += 2) {
            for (int z = z1; z <= z2; z += 2) {
                total += ground(x, z);
                count++;
            }
        }
        return Math.round((float) total / count);
    }
}
