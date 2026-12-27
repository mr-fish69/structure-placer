package org.structureplacer.ui;

import org.structureplacer.StructureType;
import org.structureplacer.mc.MinecraftFiles;
import org.structureplacer.world.Placement;

import javax.swing.*;
import java.awt.*;
import java.util.Random;

/** The settings of one structure, used both by the tool and by the window for editing a placed structure. */
final class PlacementForm extends JPanel {
    private static final String[] ROTATIONS = {"Random", "None", "90° clockwise", "180°", "90° anticlockwise"};
    private static final Random RANDOM = new Random();

    private final JComboBox<Object> comboType = new JComboBox<>();
    private final JSpinner spinnerX = coordinate(0, 30_000_000), spinnerZ = coordinate(0, 30_000_000), spinnerY = coordinate(0, 2032), spinnerDepth = coordinate(20, 4000);
    private final JRadioButton radioAuto = new JRadioButton("Automatic", true), radioExact = new JRadioButton("Floor at Y:"), radioDepth = new JRadioButton("Depth:");
    private final JComboBox<String> comboRotation = new JComboBox<>(ROTATIONS);
    private final JCheckBox checkNewLayout = new JCheckBox("New layout every time", true);
    private final JSpinner spinnerSeed = new JSpinner(new SpinnerNumberModel(1, 0, 999_999, 1));
    private final JLabel labelNote = new JLabel();
    private StructureType lastType;

    /** @param withLocation Whether to include X and Z, and leave out the option of a new layout every time. */
    PlacementForm(boolean withLocation) {
        setLayout(new GridBagLayout());
        setOpaque(false);
        for (StructureType.Group group: StructureType.Group.values()) {
            comboType.addItem(group);
            for (StructureType type: StructureType.values()) {
                if (type.group == group) {
                    comboType.addItem(type);
                }
            }
        }
        comboType.setSelectedItem(StructureType.DUNGEON);
        lastType = StructureType.DUNGEON;
        comboType.setMaximumRowCount(20);
        comboType.setPrototypeDisplayValue("Village (savanna)");
        comboType.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                if (value instanceof StructureType.Group) {
                    super.getListCellRendererComponent(list, ((StructureType.Group) value).displayName, index, false, false);
                    setFont(getFont().deriveFont(Font.BOLD));
                } else {
                    super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                    if (index >= 0) {
                        setBorder(BorderFactory.createEmptyBorder(1, 12, 1, 2));
                    }
                }
                return this;
            }

            private static final long serialVersionUID = 1L;
        });
        comboType.addActionListener(e -> {
            if (comboType.getSelectedItem() instanceof StructureType) {
                lastType = (StructureType) comboType.getSelectedItem();
            } else {
                // The group headings can't be selected
                comboType.setSelectedItem(lastType);
            }
            updateControls();
        });
        ButtonGroup group = new ButtonGroup();
        group.add(radioAuto);
        group.add(radioExact);
        group.add(radioDepth);
        radioDepth.setOpaque(false);
        radioDepth.setToolTipText("The number of blocks from the surface down to the floor");
        spinnerDepth.setToolTipText(radioDepth.getToolTipText());
        radioDepth.addActionListener(e -> updateControls());
        radioAuto.setOpaque(false);
        radioExact.setOpaque(false);
        checkNewLayout.setOpaque(false);
        radioAuto.addActionListener(e -> updateControls());
        radioExact.addActionListener(e -> updateControls());
        checkNewLayout.addActionListener(e -> updateControls());
        spinnerSeed.setEditor(new JSpinner.NumberEditor(spinnerSeed, "0"));
        labelNote.setFont(labelNote.getFont().deriveFont(labelNote.getFont().getSize2D() * 0.9f));

        int row = 0;
        add(row++, "Structure:", comboType);
        if (withLocation) {
            add(row++, "X:", spinnerX);
            add(row++, "Z:", spinnerZ);
            checkNewLayout.setSelected(false);
        }
        add(row++, "Height:", radioAuto);
        add(row++, radioExact, spinnerY);
        add(row++, radioDepth, spinnerDepth);
        add(row++, "Rotation:", comboRotation);
        if (! withLocation) {
            add(row++, null, checkNewLayout);
        }
        add(row++, "Layout no.:", spinnerSeed);
        add(row, null, labelNote);
        updateControls();
    }

    static JSpinner coordinate(int value, int limit) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(value, -limit, limit, 1));
        spinner.setEditor(new JSpinner.NumberEditor(spinner, "0"));
        ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setColumns(6);
        return spinner;
    }

    private void add(int row, Object label, JComponent component) {
        Insets insets = new Insets(2, 1, 2, 3);
        if (label != null) {
            add((label instanceof JComponent) ? (JComponent) label : new JLabel((String) label),
                    new GridBagConstraints(0, row, 1, 1, 0, 0, GridBagConstraints.LINE_START, GridBagConstraints.NONE, insets, 0, 0));
        }
        add(component, new GridBagConstraints((label != null) ? 1 : 0, row, (label != null) ? 1 : 2, 1, 1, 0, GridBagConstraints.LINE_START, GridBagConstraints.HORIZONTAL, insets, 0, 0));
    }

    void updateControls() {
        spinnerY.setEnabled(radioExact.isSelected());
        spinnerDepth.setEnabled(radioDepth.isSelected());
        spinnerSeed.setEnabled(! checkNewLayout.isSelected());
        String note = null;
        if (lastType.needsMinecraft) {
            MinecraftFiles files = MinecraftFiles.get();
            if (files == null) {
                note = "Needs the files of your Minecraft installation. Click \"Minecraft version\" to choose it.";
            } else if (! lastType.isAvailable(files)) {
                note = "Does not exist in " + files.file.getName() + ". It needs Minecraft 1.21 or later.";
            }
        }
        labelNote.setVisible(note != null);
        labelNote.setText((note != null) ? ("<html><body style='width: 130px; color: #c04000'>" + note + "</body></html>") : "");
    }

    /** Create a placement at the specified location, using the next random layout if so configured. */
    Placement createAt(int x, int z) {
        if (checkNewLayout.isSelected()) {
            // Show the number, so that a layout which turns out well can be used again
            spinnerSeed.setValue(RANDOM.nextInt(1_000_000));
        }
        return new Placement(lastType, x, radioExact.isSelected() ? (Integer) spinnerY.getValue() : (radioDepth.isSelected() ? (Integer) spinnerDepth.getValue() : null), z,
                comboRotation.getSelectedIndex() - 1, ((Integer) spinnerSeed.getValue()).longValue(), null, null, radioDepth.isSelected());
    }

    Placement create() {
        return createAt((Integer) spinnerX.getValue(), (Integer) spinnerZ.getValue());
    }

    /** @param floorY The height to suggest when the user switches to an exact height. */
    void load(Placement placement, int floorY) {
        comboType.setSelectedItem(placement.getType());
        spinnerX.setValue(placement.x);
        spinnerZ.setValue(placement.z);
        (placement.y == null ? radioAuto : (placement.relative ? radioDepth : radioExact)).setSelected(true);
        if ((placement.y != null) && placement.relative) {
            spinnerDepth.setValue(placement.y);
        }
        spinnerY.setValue(((placement.y != null) && (! placement.relative)) ? placement.y : (Integer) floorY);
        comboRotation.setSelectedIndex(placement.rotation + 1);
        spinnerSeed.setValue((int) Math.floorMod(placement.seed, 1_000_000L));
        updateControls();
    }

    void setCoordinates(Point location) {
        spinnerX.setValue(location.x);
        spinnerZ.setValue(location.y);
    }

    private static final long serialVersionUID = 1L;
}
