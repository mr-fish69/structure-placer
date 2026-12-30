package org.structureplacer.world;

import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.Platform;
import org.pepsoft.worldpainter.exporting.LayerExporter;
import org.pepsoft.worldpainter.layers.Layer;
import org.pepsoft.worldpainter.layers.exporters.ExporterSettings;
import org.pepsoft.worldpainter.layers.renderers.LayerRenderer;
import org.pepsoft.worldpainter.layers.renderers.NibbleLayerRenderer;
import org.structureplacer.StructureType;

/** The hidden layer behind the individually placed structures. It draws their marks and exports them. */
public final class PlacedStructuresLayer extends Layer {
    public static final PlacedStructuresLayer INSTANCE = new PlacedStructuresLayer();

    private static final int[] GROUP_COLOURS = {0x9B5DE5, 0xF15BB5, 0x00BBF9, 0xE63946};

    private PlacedStructuresLayer() {
        super("org.structureplacer.PlacedStructures", "Placed structures", "Structures placed with the Place Structure tool", DataSize.NIBBLE, true, PRIORITY);
    }

    @Override
    public Class<? extends LayerExporter> getExporterType() {
        return StructureExporter.class;
    }

    @Override
    public LayerExporter getExporter(Dimension dimension, Platform platform, ExporterSettings settings) {
        return new StructureExporter(dimension, platform, settings, this, area -> PlacedStructures.get(dimension), false);
    }

    @Override
    public LayerRenderer getRenderer() {
        return RENDERER;
    }

    private Object readResolve() {
        return INSTANCE;
    }

    private static final NibbleLayerRenderer RENDERER = (x, z, underlying, value) -> {
        switch (value) {
            case PlacedStructures.MARK_CENTRE:
            case PlacedStructures.MARK_EDGE:
                return 0x101010;
            case PlacedStructures.MARK_FILL:
                return 0xFFFFFF;
            default:
                if (value >= PlacedStructures.MARK_NUMBER) {
                    return 0xFFFFFF;
                }
                return ((value > 0) && (value <= StructureType.Group.values().length)) ? mix(underlying, GROUP_COLOURS[value - 1], 0.7) : underlying;
        }
    };

    static int mix(int a, int b, double amount) {
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            result |= (int) (((a >> shift) & 0xFF) * (1 - amount) + ((b >> shift) & 0xFF) * amount) << shift;
        }
        return result;
    }

    /** After all of WorldPainter's own layers that place things, so that no trees end up inside buildings. */
    static final int PRIORITY = 85;

    private static final long serialVersionUID = 1L;
}
