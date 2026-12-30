package org.structureplacer.ui;

import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.operations.MouseOrTabletOperation;
import org.structureplacer.Structure;
import org.structureplacer.mc.MinecraftFiles;
import org.structureplacer.world.PlacedStructures;
import org.structureplacer.world.Placement;

import javax.swing.*;
import java.awt.*;
import java.util.Collection;
import java.util.Collections;

/** The tool with which to place structures by clicking on the map. */
public final class PlaceStructureOperation extends MouseOrTabletOperation {
    private OptionsPanel optionsPanel;

    public PlaceStructureOperation() {
        super("Structures", "Place mineshafts, dungeons, strongholds and other Minecraft structures", "org.structureplacer.place", "structureplacer");
    }

    @Override
    public JPanel getOptionsPanel() {
        if (optionsPanel == null) {
            optionsPanel = new OptionsPanel();
        }
        return optionsPanel;
    }

    @Override
    protected void tick(int x, int z, boolean inverse, boolean first, float dynamicLevel) {
        final Dimension dimension = getDimension();
        if ((dimension == null) || (! first)) {
            return;
        }
        getOptionsPanel();
        Placement existing = PlacedStructures.find(dimension, x, z, inverse);
        if (inverse) {
            if (existing != null) {
                change(dimension, Collections.singletonList(existing), Collections.emptyList());
                optionsPanel.status("Removed: " + existing.getType());
            } else {
                Toolkit.getDefaultToolkit().beep();
            }
        } else if (existing != null) {
            edit(dimension, existing, getView());
        } else {
            place(dimension, optionsPanel.form.createAt(x, z), null, getView());
        }
    }

    /**
     * Place a structure, telling the user if that is not possible.
     *
     * @param replace The structure to replace, if any.
     */
    boolean place(Dimension dimension, Placement placement, Placement replace, Component parent) {
        Structure type = placement.getType();
        if (! dimension.isTilePresent(placement.x >> 7, placement.z >> 7)) {
            JOptionPane.showMessageDialog(parent, placement.x + ", " + placement.z + " is outside the map.", "Structure Placer", JOptionPane.WARNING_MESSAGE);
            return false;
        } else if (! type.isAvailable()) {
            if ((type.getSource() == null) && (MinecraftFiles.get() == null)) {
                MinecraftVersionDialog.choose(parent);
                optionsPanel.update();
            }
            if (! type.isAvailable()) {
                JOptionPane.showMessageDialog(parent, "<html><body style='width: 300px'>\"" + type + "\" can't be placed. " + type.getProblem() + "</body></html>",
                        "Structure Placer", JOptionPane.WARNING_MESSAGE);
                return false;
            }
        }
        if ((placement.y != null) && (! placement.relative) && ((placement.y <= dimension.getMinHeight()) || (placement.y >= dimension.getMaxHeight()))) {
            JOptionPane.showMessageDialog(parent, "The height has to be between " + (dimension.getMinHeight() + 1) + " and " + (dimension.getMaxHeight() - 1) + ".",
                    "Structure Placer", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        if (! change(dimension, (replace != null) ? Collections.singletonList(replace) : Collections.emptyList(), Collections.singletonList(placement))) {
            return false;
        }
        optionsPanel.status("Placed: " + type + ", floor at Y " + PlacedStructures.getFloorY(dimension, placement));
        return true;
    }

    boolean change(Dimension dimension, Collection<Placement> remove, Collection<Placement> add) {
        try {
            PlacedStructures.change(dimension, remove, add);
            return true;
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(getView(), "That structure could not be made:\n" + e.getMessage(), "Structure Placer", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    void edit(Dimension dimension, Placement placement, Component parent) {
        PlacementForm form = new PlacementForm(true);
        form.load(placement, PlacedStructures.getFloorY(dimension, placement));
        Object[] options = {"OK", "Remove", "Cancel"};
        int answer = JOptionPane.showOptionDialog(parent, form, "Edit structure", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (answer == 0) {
            place(dimension, form.create(), placement, parent);
        } else if (answer == 1) {
            change(dimension, Collections.singletonList(placement), Collections.emptyList());
        }
    }

    void addAtCoordinates(Dimension dimension, Component parent) {
        PlacementForm form = new PlacementForm(true);
        Point centre = getView().viewToWorld(getView().getWidth() / 2, getView().getHeight() / 2);
        form.load(optionsPanel.form.createAt(centre.x, centre.y), 0);
        form.setCoordinates(centre);
        if (JOptionPane.showConfirmDialog(parent, form, "Place at coordinates", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            place(dimension, form.create(), null, parent);
        }
    }

    void show(Placement placement) {
        getView().moveTo(placement.x, placement.z);
    }

    /** What is shown next to the map while the tool is active. */
    private final class OptionsPanel extends JPanel {
        final PlacementForm form = new PlacementForm(false);
        private final JLabel labelStatus = new JLabel(" "), labelVersion = new JLabel();

        OptionsPanel() {
            setLayout(new GridBagLayout());
            JLabel title = new JLabel("Place structures");
            title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() * 1.1f));
            JButton buttonAdd = new JButton("Place at coordinates..."), buttonList = new JButton("List of structures..."), buttonVersion = new JButton("Minecraft version..."),
                    buttonMods = new JButton("Mods and datapacks...");
            buttonAdd.addActionListener(e -> {
                if (getDimension() != null) {
                    addAtCoordinates(getDimension(), this);
                    getDimension().armSavePoint();
                }
            });
            buttonList.addActionListener(e -> {
                if (getDimension() != null) {
                    new PlacedStructuresDialog(SwingUtilities.getWindowAncestor(this), PlaceStructureOperation.this, getDimension()).setVisible(true);
                }
            });
            buttonVersion.addActionListener(e -> {
                MinecraftVersionDialog.choose(this);
                update();
            });
            buttonMods.addActionListener(e -> {
                new ModsDialog(SwingUtilities.getWindowAncestor(this)).setVisible(true);
                form.fillTypes();
                if (getDimension() != null) {
                    // The marks of structures of which the mod was missing may be back
                    getView().repaint();
                }
            });
            GridBagConstraints c = new GridBagConstraints(0, GridBagConstraints.RELATIVE, 1, 1, 1, 0, GridBagConstraints.FIRST_LINE_START, GridBagConstraints.HORIZONTAL, new Insets(2, 2, 2, 2), 0, 0);
            add(title, c);
            add(new JLabel("<html><body style='width: 140px'><b>Click</b> to place<br><b>Click a mark</b> to edit<br><b>Right-click</b> to remove</body></html>"), c);
            add(form, c);
            add(labelStatus, c);
            add(buttonAdd, c);
            add(buttonList, c);
            add(buttonMods, c);
            add(buttonVersion, c);
            add(labelVersion, c);
            c.weighty = 1;
            add(Box.createGlue(), c);
            update();
        }

        void status(String text) {
            labelStatus.setText("<html><body style='width: 140px'>" + text + "</body></html>");
        }

        void update() {
            MinecraftFiles files = MinecraftFiles.get();
            labelVersion.setText("<html><body style='width: 140px'>" + ((files != null) ? ("Using " + files.file.getName()) : "No Minecraft version chosen") + "</body></html>");
            form.updateControls();
        }

        private static final long serialVersionUID = 1L;
    }
}
