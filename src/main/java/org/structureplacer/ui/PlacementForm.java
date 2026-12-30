package org.structureplacer.ui;

import org.structureplacer.Structure;
import org.structureplacer.StructureType;
import org.structureplacer.mods.ModLibrary;
import org.structureplacer.world.Placement;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** The settings of one structure, used both by the tool and by the window for editing a placed structure. */
final class PlacementForm extends JPanel {
    private static final String[] ROTATIONS = {"Random", "None", "90° clockwise", "180°", "90° anticlockwise"};
    private static final Random RANDOM = new Random();

    private final JComboBox<Object> comboType = new JComboBox<>() {
        private boolean layingOut;

        @Override
        public void doLayout() {
            layingOut = true;
            super.doLayout();
            layingOut = false;
        }

        /** The list takes its width from this. Make that wide enough for the names, even if there is little room for the box itself. */
        @Override
        public Dimension getSize() {
            Dimension size = super.getSize();
            return layingOut ? size : new Dimension(Math.max(size.width, listWidth), size.height);
        }

        private static final long serialVersionUID = 1L;
    };
    private int listWidth;
    private final JSpinner spinnerX = coordinate(0, 30_000_000), spinnerZ = coordinate(0, 30_000_000), spinnerY = coordinate(0, 2032), spinnerDepth = coordinate(20, 4000);
    private final JRadioButton radioAuto = new JRadioButton("Automatic", true), radioExact = new JRadioButton("Floor at Y:"), radioDepth = new JRadioButton("Depth:");
    private final JComboBox<String> comboRotation = new JComboBox<>(ROTATIONS);
    private final JCheckBox checkNewLayout = new JCheckBox("New layout every time", true);
    private final JSpinner spinnerSeed = new JSpinner(new SpinnerNumberModel(1, 0, 999_999, 1));
    private final JLabel labelNote = new JLabel();
    private final JLabel labelFind = new JLabel("Find:");
    private final JTextField fieldFind = new JTextField();
    private Structure lastType = StructureType.DUNGEON;
    private boolean filling;

    /** @param withLocation Whether to include X and Z, and leave out the option of a new layout every time. */
    PlacementForm(boolean withLocation) {
        setLayout(new GridBagLayout());
        setOpaque(false);
        fillTypes();
        comboType.setMaximumRowCount(20);
        comboType.setPrototypeDisplayValue("Village (savanna)");
        comboType.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                if (value instanceof String) {
                    super.getListCellRendererComponent(list, value, index, false, false);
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
        fieldFind.setToolTipText("Type part of a name to shorten the list of structures");
        fieldFind.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { fillTypes(); }
            @Override public void removeUpdate(DocumentEvent e) { fillTypes(); }
            @Override public void changedUpdate(DocumentEvent e) { fillTypes(); }
        });
        comboType.addActionListener(e -> {
            if (filling) {
                return;
            }
            if (comboType.getSelectedItem() instanceof Structure) {
                lastType = (Structure) comboType.getSelectedItem();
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
        add(row++, labelFind, fieldFind);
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
        boolean mods = ! ModLibrary.getEntries().isEmpty();
        labelFind.setVisible(mods);
        fieldFind.setVisible(mods);
        comboType.setToolTipText((lastType.getSource() != null) ? (lastType.getDisplayName() + " – " + lastType.getSource()) : lastType.getDisplayName());
        String note = lastType.isAvailable() ? lastType.getRemark() : lastType.getProblem();
        labelNote.setVisible(note != null);
        labelNote.setText((note != null) ? ("<html><body style='width: 130px; color: #c04000'>" + note + "</body></html>") : "");
    }

    /** Fill the list with all structures, or those whose name or mod contains what the user is looking for. */
    void fillTypes() {
        final String find = fieldFind.getText().trim().toLowerCase(Locale.ROOT);
        final Structure selected = ModLibrary.find(lastType.getId());
        Structure first = null;
        boolean found = false;
        filling = true;
        try {
            comboType.removeAllItems();
            for (Map.Entry<String, List<Structure>> group: ModLibrary.getGroups().entrySet()) {
                boolean headingAdded = false, all = group.getKey().toLowerCase(Locale.ROOT).contains(find);
                for (Structure structure: group.getValue()) {
                    if (all || structure.getDisplayName().toLowerCase(Locale.ROOT).contains(find)) {
                        if (! headingAdded) {
                            comboType.addItem(group.getKey());
                            headingAdded = true;
                        }
                        comboType.addItem(structure);
                        first = (first == null) ? structure : first;
                        found |= structure == selected;
                    }
                }
            }
            if ((! found) && (find.isEmpty() || (first == null))) {
                // Such as one from a mod which has been removed
                comboType.addItem(selected);
                found = true;
            }
            FontMetrics metrics = comboType.getFontMetrics(comboType.getFont());
            listWidth = 0;
            for (int i = 0; i < comboType.getItemCount(); i++) {
                listWidth = Math.min(Math.max(listWidth, metrics.stringWidth(comboType.getItemAt(i).toString()) + 40), 450);
            }
            lastType = found ? selected : first;
            comboType.setSelectedItem(lastType);
        } finally {
            filling = false;
        }
        updateControls();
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
        lastType = placement.getType();
        fillTypes();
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
