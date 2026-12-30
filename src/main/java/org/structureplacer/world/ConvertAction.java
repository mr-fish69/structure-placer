package org.structureplacer.world;

import org.pepsoft.worldpainter.Dimension;

import javax.swing.JOptionPane;
import java.util.Collections;
import java.util.List;

/** Turns a layer of random structures into individually placed ones. */
final class ConvertAction {
    private ConvertAction() {
    }

    static void convert(RandomStructures layer, Dimension dimension) {
        List<Placement> placements = layer.getPlacements(dimension);
        if (placements.isEmpty()) {
            JOptionPane.showMessageDialog(null, "There are no structures in the painted area yet.\nPaint a larger area, or lower the distance between structures.",
                    layer.getName(), JOptionPane.INFORMATION_MESSAGE);
            return;
        } else if (! placements.stream().allMatch(p -> p.getType().isAvailable())) {
            String problem = placements.stream().filter(p -> ! p.getType().isAvailable()).map(p -> p.getType() + ": " + p.getType().getProblem()).findFirst().orElse("");
            JOptionPane.showMessageDialog(null, "<html><body style='width: 300px'>Some of these structures are not available.<br><br>" + problem + "</body></html>",
                    layer.getName(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (JOptionPane.showConfirmDialog(null, "Turn this layer into " + placements.size() + " separate structure" + ((placements.size() == 1) ? "" : "s")
                        + "?\nThe painted area of this layer will be cleared.", layer.getName(), JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            PlacedStructures.change(dimension, Collections.emptyList(), placements);
            dimension.clearLayerData(layer);
            dimension.armSavePoint();
        }
    }
}
