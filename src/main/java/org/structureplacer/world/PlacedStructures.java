package org.structureplacer.world;

import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.HeightTransform;
import org.pepsoft.worldpainter.layers.exporters.ExporterSettings;
import org.structureplacer.Structure;

import java.util.*;

/**
 * The structures which have been placed individually in one dimension. The details are kept here, in the settings of
 * the {@link PlacedStructuresLayer}, which are saved with the world. The marks on the map decide which of them exist:
 * a structure of which the mark has been undone or erased is no longer there, and comes back if that is redone.
 *
 * <p>For that reason the details of recently removed structures are kept, and every mark contains the number of the
 * structure it belongs to, in the eight blocks around its centre.
 */
public final class PlacedStructures implements ExporterSettings {
    static final int MARK_CENTRE = 15, MARK_FILL = 14, MARK_EDGE = 13;
    /** The lowest of the eight values with which the number of a structure is stored; they are drawn like MARK_FILL. */
    static final int MARK_NUMBER = 5;

    private static final int[][] NUMBER_POSITIONS = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};
    /** How many structures to remember which are no longer on the map, in case that is undone. */
    private static final int MAX_REMEMBERED = 200;

    private static final class Entry implements java.io.Serializable {
        final Placement placement;
        final Placement.Outline outline;
        final int number;
        /** The location of the mark, which differs from that of the structure if there already is a mark there. */
        final int markX, markZ;

        Entry(Placement placement, Placement.Outline outline, int number, int markX, int markZ) {
            this.placement = placement;
            this.outline = outline;
            this.number = number;
            this.markX = markX;
            this.markZ = markZ;
        }

        boolean isLive(Dimension dimension) {
            if ((placement.getType() == null) || (dimension.getLayerValueAt(PlacedStructuresLayer.INSTANCE, markX, markZ) != MARK_CENTRE)) {
                return false;
            }
            int found = 0;
            for (int[] p: NUMBER_POSITIONS) {
                found = (found << 3) | ((dimension.getLayerValueAt(PlacedStructuresLayer.INSTANCE, markX + p[0], markZ + p[1]) - MARK_NUMBER) & 7);
            }
            return found == number;
        }

        private static final long serialVersionUID = 1L;
    }

    private final List<Entry> entries = new ArrayList<>();

    private static List<Entry> all(Dimension dimension) {
        ExporterSettings settings = (dimension != null) ? dimension.getLayerSettings(PlacedStructuresLayer.INSTANCE) : null;
        return (settings instanceof PlacedStructures) ? ((PlacedStructures) settings).entries : Collections.emptyList();
    }

    private static List<Entry> live(Dimension dimension) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry: all(dimension)) {
            if (entry.isLive(dimension)) {
                result.add(entry);
            }
        }
        return result;
    }

    /** The structures currently placed in a dimension. */
    public static List<Placement> get(Dimension dimension) {
        List<Placement> result = new ArrayList<>();
        live(dimension).forEach(e -> result.add(e.placement));
        return result;
    }

    /** The height at which the floor of a placed structure ended up when it was placed. */
    public static int getFloorY(Dimension dimension, Placement placement) {
        for (Entry entry: live(dimension)) {
            if (entry.placement == placement) {
                return entry.outline.floorY;
            }
        }
        return 0;
    }

    /**
     * Find the placed structure at a location.
     *
     * @param outline Whether anywhere inside the outline counts, or only the mark itself.
     */
    public static Placement find(Dimension dimension, int x, int z, boolean outline) {
        Entry nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Entry entry: live(dimension)) {
            double distance = Math.hypot(entry.markX - x, entry.markZ - z);
            if ((distance < nearestDistance) && ((distance <= MARK_RADIUS + 1) || (outline && entry.outline.contains(x, z)))) {
                nearest = entry;
                nearestDistance = distance;
            }
        }
        return (nearest != null) ? nearest.placement : null;
    }

    /** Remove and/or add structures. */
    public static void change(Dimension dimension, Collection<Placement> remove, Collection<Placement> add) {
        final List<Entry> known = new ArrayList<>(all(dimension)), live = live(dimension);
        live.removeIf(e -> remove.contains(e.placement));
        int number = 0;
        for (Entry entry: known) {
            number = Math.max(number, entry.number);
        }
        for (Placement placement: add) {
            // Two structures of the same type at the same spot are never intended
            live.removeIf(e -> (e.placement.x == placement.x) && (e.placement.z == placement.z) && e.placement.getType().getId().equals(placement.getType().getId())
                    && Objects.equals(e.placement.y, placement.y) && (e.placement.relative == placement.relative));
            int[] mark = findSpot(dimension, live, placement.x, placement.z);
            Entry entry = new Entry(placement, placement.outline(dimension), ++number & 0xFFFFFF, mark[0], mark[1]);
            live.add(entry);
            known.add(entry);
        }
        PlacedStructures settings = new PlacedStructures();
        settings.entries.addAll(known);
        int excess = known.size() - live.size() - MAX_REMEMBERED;
        for (Iterator<Entry> i = settings.entries.iterator(); i.hasNext() && (excess > 0); ) {
            if (! live.contains(i.next())) {
                i.remove();
                excess--;
            }
        }
        final boolean inhibited = dimension.isEventsInhibited();
        if (! inhibited) {
            dimension.setEventsInhibited(true);
        }
        try {
            dimension.clearLayerData(PlacedStructuresLayer.INSTANCE);
            dimension.setLayerSettings(PlacedStructuresLayer.INSTANCE, settings);
            draw(dimension, live);
        } finally {
            if (! inhibited) {
                dimension.setEventsInhibited(false);
            }
        }
    }

    /** Find a spot for a mark, as close as possible to the structure, where it does not touch another mark. */
    private static int[] findSpot(Dimension dimension, List<Entry> entries, int x, int z) {
        final int step = 2 * MARK_RADIUS + 2;
        for (int radius = 0; radius < 12; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    int mx = x + dx * step, mz = z + dz * step;
                    boolean free = true;
                    for (int corner = 0; corner < 4; corner++) {
                        free &= dimension.isTilePresent((mx - 1 + 2 * (corner & 1)) >> 7, (mz - 1 + (corner & 2)) >> 7);
                    }
                    for (Entry entry: entries) {
                        free &= Math.max(Math.abs(entry.markX - mx), Math.abs(entry.markZ - mz)) >= 4;
                    }
                    if (free) {
                        return new int[] {mx, mz};
                    }
                    if (radius == 0) {
                        // At the very edge of the map; move the mark inwards by a block or two
                        for (int nx = -2; nx <= 2; nx += 4) {
                            for (int nz = -2; nz <= 2; nz += 4) {
                                if (entries.stream().noneMatch(e -> Math.max(Math.abs(e.markX - x), Math.abs(e.markZ - z)) < 6)
                                        && dimension.isTilePresent((x + nx) >> 7, (z + nz) >> 7) && dimension.isTilePresent((x + nx / 2) >> 7, (z + nz / 2) >> 7)
                                        && dimension.isTilePresent(x >> 7, (z + nz) >> 7) && dimension.isTilePresent((x + nx) >> 7, z >> 7)) {
                                    return new int[] {x + nx / 2, z + nz / 2};
                                }
                            }
                        }
                    }
                }
            }
        }
        throw new IllegalArgumentException("there are too many structures close together here");
    }

    private static void draw(Dimension dimension, List<Entry> entries) {
        for (Entry entry: entries) {
            int[] r = entry.outline.rectangles;
            int value = Math.min(1 + entry.placement.getType().getGroup().ordinal(), MARK_NUMBER - 1);
            for (int i = 0; i < r.length; i += 4) {
                for (int x = r[i]; x <= r[i + 2]; x++) {
                    for (int z = r[i + 1]; z <= r[i + 3]; z++) {
                        mark(dimension, x, z, value);
                    }
                }
            }
        }
        for (Entry entry: entries) {
            for (int dx = -MARK_RADIUS; dx <= MARK_RADIUS; dx++) {
                for (int dz = -MARK_RADIUS; dz <= MARK_RADIUS; dz++) {
                    double distance = Math.hypot(dx, dz);
                    if (distance <= MARK_RADIUS + 0.3) {
                        mark(dimension, entry.markX + dx, entry.markZ + dz, (distance > MARK_RADIUS - 0.8) ? MARK_EDGE : MARK_FILL);
                    }
                }
            }
        }
        // Do the centres last, since they are what keeps the structures alive
        for (Entry entry: entries) {
            mark(dimension, entry.markX, entry.markZ, MARK_CENTRE);
            for (int i = 0; i < 8; i++) {
                mark(dimension, entry.markX + NUMBER_POSITIONS[i][0], entry.markZ + NUMBER_POSITIONS[i][1], MARK_NUMBER + ((entry.number >> (21 - 3 * i)) & 7));
            }
        }
    }

    private static void mark(Dimension dimension, int x, int z, int value) {
        if (dimension.isTilePresent(x >> 7, z >> 7)) {
            dimension.setLayerValueAt(PlacedStructuresLayer.INSTANCE, x, z, value);
        }
    }

    // ExporterSettings

    /** Always true, so that structures are also exported to regions without a mark which they extend into. */
    @Override
    public boolean isApplyEverywhere() {
        return true;
    }

    @Override
    public PlacedStructuresLayer getLayer() {
        return PlacedStructuresLayer.INSTANCE;
    }

    @Override
    public void setMinMaxHeight(int oldMinHeight, int newMinHeight, int oldMaxHeight, int newMaxHeight, HeightTransform transform) {
        entries.replaceAll(e -> {
            Structure type = e.placement.getType();
            return ((type != null) && (e.placement.y != null) && (! e.placement.relative)) ? new Entry(e.placement.withY(transform.transformHeight((int) e.placement.y)), e.outline, e.number, e.markX, e.markZ) : e;
        });
    }

    @Override
    @SuppressWarnings("MethodDoesntCallSuperMethod")
    public PlacedStructures clone() {
        PlacedStructures clone = new PlacedStructures();
        clone.entries.addAll(entries);
        return clone;
    }

    public static final int MARK_RADIUS = 4;

    private static final long serialVersionUID = 1L;
}
