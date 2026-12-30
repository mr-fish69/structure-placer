package org.structureplacer.gen;

import java.util.List;

/** The land after it has been brought level with the buildings standing on it, sloping off gently around them. */
public final class LevelledTerrain implements Terrain {
    /** How far from a building the land is still adjusted. */
    public static final int REACH = 9;
    /** The largest height difference which is still evened out. */
    private static final int MAX_DIFFERENCE = 24;

    private final Terrain terrain;
    private final List<Blocks.Pad> pads;

    public LevelledTerrain(Terrain terrain, List<Blocks.Pad> pads) {
        this.terrain = terrain;
        this.pads = pads;
    }

    @Override
    public int ground(int x, int z) {
        final int ground = terrain.ground(x, z);
        double totalWeight = 0, total = 0;
        for (Blocks.Pad pad: pads) {
            double distance = pad.box.distance(x, z);
            if (distance >= REACH) {
                continue;
            }
            int difference = pad.groundY - ground;
            if (Math.abs(difference) > MAX_DIFFERENCE) {
                continue;
            }
            if (distance == 0) {
                return pad.groundY;
            }
            double weight = 1 - distance / REACH;
            weight *= weight * (3 - 2 * weight);
            totalWeight += weight;
            total += weight * difference;
        }
        if (totalWeight == 0) {
            return ground;
        }
        int result = ground + (int) Math.round(total / Math.max(totalWeight, 1));
        // Never dig dry land away to below the water, which would leave a dry pit next to it
        int fluid = terrain.fluid(x, z);
        return ((result < ground) && (fluid >= result) && (fluid <= ground)) ? Math.min(ground, Math.max(result, fluid)) : result;
    }

    @Override
    public int fluid(int x, int z) {
        return terrain.fluid(x, z);
    }

    @Override
    public int minY() {
        return terrain.minY();
    }

    @Override
    public int maxY() {
        return terrain.maxY();
    }
}
