package org.structureplacer.world;

import org.pepsoft.worldpainter.Dimension;
import org.structureplacer.gen.Terrain;

/** The land of a WorldPainter dimension. */
public final class DimensionTerrain implements Terrain {
    private final Dimension dimension;
    private final int minY, maxY, defaultGround;

    /** Beyond the edges of the map the land is taken to be as high as it is at the specified location. */
    public DimensionTerrain(Dimension dimension, int x, int z) {
        this.dimension = dimension;
        minY = dimension.getMinHeight();
        maxY = dimension.getMaxHeight() - 1;
        defaultGround = dimension.getIntHeightAt(x, z, (minY + maxY) / 2);
    }

    @Override
    public int ground(int x, int z) {
        return dimension.getIntHeightAt(x, z, defaultGround);
    }

    @Override
    public int fluid(int x, int z) {
        return dimension.isTilePresent(x >> 7, z >> 7) ? dimension.getWaterLevelAt(x, z) : Integer.MIN_VALUE;
    }

    @Override
    public int minY() {
        return minY;
    }

    @Override
    public int maxY() {
        return maxY;
    }
}
