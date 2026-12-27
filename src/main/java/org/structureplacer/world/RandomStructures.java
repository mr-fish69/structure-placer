package org.structureplacer.world;

import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.HeightTransform;
import org.pepsoft.worldpainter.Platform;
import org.pepsoft.worldpainter.Tile;
import org.pepsoft.worldpainter.exporting.LayerExporter;
import org.pepsoft.worldpainter.layers.CustomLayer;
import org.pepsoft.worldpainter.layers.exporters.ExporterSettings;
import org.pepsoft.worldpainter.layers.renderers.BitLayerRenderer;
import org.pepsoft.worldpainter.layers.renderers.DimensionAwareRenderer;
import org.pepsoft.worldpainter.layers.renderers.LayerRenderer;
import org.structureplacer.StructureType;

import javax.swing.AbstractAction;
import javax.swing.Action;
import java.awt.Color;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.util.*;

/**
 * A custom layer to paint where structures should be scattered at random. WorldPainter shows the name of this class in
 * its menu ("Add a RandomStructures layer...").
 */
public final class RandomStructures extends CustomLayer {
    private RandomStructuresSettings settings;

    public RandomStructures(String name, RandomStructuresSettings settings, Color colour) {
        super(name, "Structures scattered at random", DataSize.BIT, PlacedStructuresLayer.PRIORITY - 1, colour);
        this.settings = settings;
        setOpacity(0.35f);
    }

    public RandomStructuresSettings getSettings() {
        return settings;
    }

    public void setSettings(RandomStructuresSettings settings) {
        this.settings = settings;
    }

    /** All the structures this layer results in. */
    public List<Placement> getPlacements(Dimension dimension) {
        int x1 = Integer.MAX_VALUE, z1 = Integer.MAX_VALUE, x2 = Integer.MIN_VALUE, z2 = Integer.MIN_VALUE;
        for (Point coords: dimension.getTileCoords()) {
            Tile tile = dimension.getTile(coords);
            if ((tile != null) && tile.hasLayer(this)) {
                x1 = Math.min(x1, coords.x << 7);
                z1 = Math.min(z1, coords.y << 7);
                x2 = Math.max(x2, (coords.x << 7) + 127);
                z2 = Math.max(z2, (coords.y << 7) + 127);
            }
        }
        return (x1 > x2) ? Collections.emptyList() : settings.inArea(x1, z1, x2, z2, (x, z) -> dimension.getBitLayerValueAt(this, x, z));
    }

    // CustomLayer

    @Override
    public void setMinMaxHeight(int oldMinHeight, int newMinHeight, int oldMaxHeight, int newMaxHeight, HeightTransform transform) {
        super.setMinMaxHeight(oldMinHeight, newMinHeight, oldMaxHeight, newMaxHeight, transform);
        if ((settings.from != null) && (settings.to != null) && (! settings.relative)) {
            settings = new RandomStructuresSettings(settings.getWeights(), settings.spacing, settings.chance, transform.transformHeight((int) settings.from),
                    transform.transformHeight((int) settings.to), false, settings.rotation, settings.seed);
        }
    }

    @Override
    public String getType() {
        return "Random structures";
    }

    @Override
    public Class<? extends LayerExporter> getExporterType() {
        return StructureExporter.class;
    }

    @Override
    public LayerExporter getExporter(Dimension dimension, Platform platform, ExporterSettings exporterSettings) {
        if (exporterSettings instanceof Preview) {
            // Show one example in the middle of the preview
            StructureType type = settings.getWeights().keySet().stream().findFirst().orElse(null);
            List<Placement> example = (type != null) ? Collections.singletonList(new Placement(type, 64, null, 64, 0, settings.seed, null, null)) : Collections.emptyList();
            return new StructureExporter(dimension, platform, null, this, area -> example, true);
        }
        return new StructureExporter(dimension, platform, null, this,
                area -> settings.inArea(area.x, area.y, area.x + area.width - 1, area.y + area.height - 1, (x, z) -> dimension.getBitLayerValueAt(this, x, z)), false);
    }

    @Override
    public LayerRenderer getRenderer() {
        LayerRenderer base = super.getRenderer();
        return (base instanceof BitLayerRenderer) ? new Renderer((BitLayerRenderer) base) : base;
    }

    @Override
    public List<Action> getActions() {
        AbstractAction action = new AbstractAction("Turn into individually placed structures") {
            @Override
            public void actionPerformed(ActionEvent e) {
                Dimension dimension = (Dimension) getValue(KEY_DIMENSION);
                if (dimension != null) {
                    ConvertAction.convert(RandomStructures.this, dimension);
                }
            }

            private static final long serialVersionUID = 1L;
        };
        action.putValue(Action.SHORT_DESCRIPTION, "Replace this layer with separate structures, so you can move, change or remove each of them");
        return Collections.singletonList(action);
    }

    /** Marks the spots where the structures are going to be. */
    private final class Renderer implements BitLayerRenderer, DimensionAwareRenderer {
        private final BitLayerRenderer base;
        private final RandomStructuresSettings settings = RandomStructures.this.settings;
        private final Map<StructureType, Integer> types = settings.getWeights();
        private Dimension dimension;
        private int lastCellX = Integer.MIN_VALUE, lastCellZ;
        private Placement last;

        Renderer(BitLayerRenderer base) {
            this.base = base;
        }

        @Override
        public void setDimension(Dimension dimension) {
            this.dimension = dimension;
        }

        @Override
        public synchronized int getPixelColour(int x, int z, int underlying, boolean value) {
            if (! value) {
                return underlying;
            }
            int cellX = Math.floorDiv(x, settings.spacing), cellZ = Math.floorDiv(z, settings.spacing);
            if ((cellX != lastCellX) || (cellZ != lastCellZ)) {
                last = settings.inCell(cellX, cellZ, types);
                lastCellX = cellX;
                lastCellZ = cellZ;
            }
            if (last != null) {
                double distance = Math.hypot(last.x - x, last.z - z);
                if ((distance <= PlacedStructures.MARK_RADIUS + 0.3) && ((dimension == null) || dimension.getBitLayerValueAt(RandomStructures.this, last.x, last.z))) {
                    return (distance > PlacedStructures.MARK_RADIUS - 0.8) ? 0x101010 : last.getType().colour;
                }
            }
            return base.getPixelColour(x, z, underlying, true);
        }
    }

    /** Passed by the layer settings window to the exporter when it wants a preview. */
    public static final class Preview implements ExporterSettings {
        private final RandomStructures layer;

        public Preview(RandomStructures layer) {
            this.layer = layer;
        }

        @Override
        public boolean isApplyEverywhere() {
            return false;
        }

        @Override
        public RandomStructures getLayer() {
            return layer;
        }

        @Override
        @SuppressWarnings("MethodDoesntCallSuperMethod")
        public Preview clone() {
            return new Preview(layer);
        }

        private static final long serialVersionUID = 1L;
    }

    private static final long serialVersionUID = 1L;
}
