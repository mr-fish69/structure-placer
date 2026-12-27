package org.structureplacer;

import org.pepsoft.worldpainter.Platform;
import org.pepsoft.worldpainter.layers.CustomLayer;
import org.pepsoft.worldpainter.layers.Layer;
import org.pepsoft.worldpainter.layers.LayerEditor;
import org.pepsoft.worldpainter.operations.Operation;
import org.pepsoft.worldpainter.plugins.AbstractPlugin;
import org.pepsoft.worldpainter.plugins.CustomLayerProvider;
import org.pepsoft.worldpainter.plugins.LayerEditorProvider;
import org.pepsoft.worldpainter.plugins.OperationProvider;
import org.structureplacer.ui.PlaceStructureOperation;
import org.structureplacer.ui.RandomStructuresEditor;
import org.structureplacer.world.RandomStructures;

import java.util.Collections;
import java.util.List;

/** Adds the Place Structure tool and the random structures layer to WorldPainter. */
public class StructurePlacerPlugin extends AbstractPlugin implements OperationProvider, CustomLayerProvider, LayerEditorProvider {
    /** Keep this the same as the version in pom.xml. */
    public static final String VERSION = "1.0.0";

    public StructurePlacerPlugin() {
        super("Structure Placer", VERSION);
    }

    @Override
    public List<Operation> getOperations() {
        return Collections.singletonList(new PlaceStructureOperation());
    }

    @Override
    public List<Class<? extends CustomLayer>> getCustomLayers() {
        return Collections.singletonList(RandomStructures.class);
    }

    @Override
    @SuppressWarnings("unchecked") // Guaranteed by the check
    public <L extends Layer> LayerEditor<L> createLayerEditor(Platform platform, Class<L> layerType) {
        return RandomStructures.class.isAssignableFrom(layerType) ? (LayerEditor<L>) new RandomStructuresEditor() : null;
    }
}
