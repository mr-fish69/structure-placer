package org.structureplacer.ui;

import org.pepsoft.worldpainter.layers.AbstractLayerEditor;
import org.pepsoft.worldpainter.layers.exporters.ExporterSettings;
import org.pepsoft.worldpainter.layers.renderers.PaintPicker;
import org.structureplacer.Structure;
import org.structureplacer.StructureType;
import org.structureplacer.mods.ModLibrary;
import org.structureplacer.world.Placement;
import org.structureplacer.world.RandomStructures;
import org.structureplacer.world.RandomStructuresSettings;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;

/** The settings of a layer of random structures. */
public final class RandomStructuresEditor extends AbstractLayerEditor<RandomStructures> {
    private final JTextField fieldName = new JTextField(20);
    private final PaintPicker paintPicker = new PaintPicker();
    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JSpinner spinnerSpacing = new JSpinner(new SpinnerNumberModel(160, 12, 10_000, 10)), spinnerChance = new JSpinner(new SpinnerNumberModel(80, 1, 100, 5));
    private final JRadioButton radioAuto = new JRadioButton("Automatic", true), radioRange = new JRadioButton("Floor between Y"),
            radioDepth = new JRadioButton("Between");
    private final JSpinner spinnerFrom = PlacementForm.coordinate(-40, 2032), spinnerTo = PlacementForm.coordinate(40, 2032),
            spinnerShallow = PlacementForm.coordinate(20, 4000), spinnerDeep = PlacementForm.coordinate(60, 4000);
    private final JSpinner spinnerSeed = new JSpinner(new SpinnerNumberModel(1, 0, 999_999, 1));
    private final JLabel labelNote = new JLabel();
    private boolean loading;

    public RandomStructuresEditor() {
        setLayout(new GridBagLayout());
        ButtonGroup group = new ButtonGroup();
        group.add(radioAuto);
        group.add(radioRange);
        group.add(radioDepth);
        table.getColumnModel().getColumn(0).setPreferredWidth(30);
        table.getColumnModel().getColumn(1).setPreferredWidth(210);
        table.getColumnModel().getColumn(2).setPreferredWidth(70);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.setRowSelectionAllowed(false);
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new Dimension(330, 230));
        final JTextField fieldFind = new JTextField(20);
        final TableRowSorter<Model> sorter = new TableRowSorter<>(model);
        for (int i = 0; i < 3; i++) {
            sorter.setSortable(i, false);
        }
        table.setRowSorter(sorter);
        fieldFind.getDocument().addDocumentListener(new DocumentListener() {
            private void find() {
                String text = fieldFind.getText().trim();
                sorter.setRowFilter(text.isEmpty() ? null : RowFilter.regexFilter("(?iu)" + Pattern.quote(text), 1));
            }

            @Override public void insertUpdate(DocumentEvent e) { find(); }
            @Override public void removeUpdate(DocumentEvent e) { find(); }
            @Override public void changedUpdate(DocumentEvent e) { find(); }
        });
        JButton buttonShuffle = new JButton("Shuffle");
        buttonShuffle.addActionListener(e -> spinnerSeed.setValue(new Random().nextInt(1_000_000)));

        spinnerSeed.setEditor(new JSpinner.NumberEditor(spinnerSeed, "0"));

        int row = 0;
        add(row++, "Name:", fieldName);
        add(row++, "Paint:", paintPicker);
        add(new JLabel("Structures, and how common each is compared to the others:"), constraints(0, row++, 2));
        if (! ModLibrary.getEntries().isEmpty()) {
            add(row++, "Find:", fieldFind);
        }
        GridBagConstraints c = constraints(0, row++, 2);
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        add(scrollPane, c);
        add(row++, "Distance:", line(new JLabel("one every"), spinnerSpacing, new JLabel("blocks")));
        add(row++, "Chance:", line(spinnerChance, new JLabel("% at each spot")));
        add(row++, "Height:", radioAuto);
        add(row++, "", line(radioRange, spinnerFrom, new JLabel("and"), spinnerTo));
        add(row++, "", line(radioDepth, spinnerShallow, new JLabel("and"), spinnerDeep, new JLabel("blocks below the surface")));
        add(row++, "Arrangement:", line(spinnerSeed, buttonShuffle));
        add(labelNote, constraints(0, row, 2));

        model.addTableModelListener(e -> changed());
        for (JSpinner spinner: new JSpinner[] {spinnerSpacing, spinnerChance, spinnerFrom, spinnerTo, spinnerShallow, spinnerDeep, spinnerSeed}) {
            spinner.addChangeListener(e -> changed());
        }
        radioAuto.addActionListener(e -> changed());
        radioRange.addActionListener(e -> changed());
        radioDepth.addActionListener(e -> changed());
        fieldName.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { changed(); }
            @Override public void removeUpdate(DocumentEvent e) { changed(); }
            @Override public void changedUpdate(DocumentEvent e) { changed(); }
        });
    }

    private static GridBagConstraints constraints(int column, int row, int width) {
        return new GridBagConstraints(column, row, width, 1, (column + width == 2) ? 1 : 0, 0, GridBagConstraints.LINE_START,
                GridBagConstraints.NONE, new Insets(3, 3, 3, 3), 0, 0);
    }

    private void add(int row, String label, JComponent component) {
        add(new JLabel(label), constraints(0, row, 1));
        add(component, constraints(1, row, 1));
    }

    private static JPanel line(JComponent... components) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        for (JComponent component: components) {
            panel.add(component);
        }
        return panel;
    }

    private void changed() {
        spinnerFrom.setEnabled(radioRange.isSelected());
        spinnerTo.setEnabled(radioRange.isSelected());
        spinnerShallow.setEnabled(radioDepth.isSelected());
        spinnerDeep.setEnabled(radioDepth.isSelected());
        updateNote();
        if ((! loading) && (context != null)) {
            context.settingsChanged();
        }
    }

    private void updateNote() {
        String note = "Black-rimmed dots on the map show where they will be.";
        Structure largest = null;
        for (Structure type: model.weights.keySet()) {
            if ((largest == null) || (type.getSize() > largest.getSize())) {
                largest = type;
            }
            if (type.isAvailable() && (type.getReach() > Placement.REACH)) {
                note = type + " is too large for this layer. Place it with the Structures tool instead.";
                largest = null;
                break;
            }
            if (! type.isAvailable()) {
                note = type + ": " + type.getProblem();
                largest = null;
                break;
            }
        }
        if ((largest != null) && ((Integer) spinnerSpacing.getValue() < largest.getSize())) {
            note = largest + ": up to about " + largest.getSize() + " blocks across, so at this distance they can overlap.";
        } else if ((! radioAuto.isSelected()) && model.weights.keySet().stream().noneMatch(Structure::hasHeightRange)) {
            note = "The height only applies to underground structures.";
        }
        labelNote.setText("<html><body style='width: 260px'>" + note + "</body></html>");
    }

    private RandomStructuresSettings createSettings() {
        boolean range = radioRange.isSelected(), depth = radioDepth.isSelected();
        return new RandomStructuresSettings(model.weights, (Integer) spinnerSpacing.getValue(), (Integer) spinnerChance.getValue(),
                range ? (Integer) spinnerFrom.getValue() : (depth ? (Integer) spinnerShallow.getValue() : null),
                range ? (Integer) spinnerTo.getValue() : (depth ? (Integer) spinnerDeep.getValue() : null), depth,
                Placement.RANDOM_ROTATION, ((Integer) spinnerSeed.getValue()).longValue());
    }

    // LayerEditor

    @Override
    public RandomStructures createLayer() {
        Map<Structure, Integer> weights = new LinkedHashMap<>();
        weights.put(StructureType.DUNGEON, 5);
        return new RandomStructures("Random structures", new RandomStructuresSettings(weights, 100, 80, null, null, false, Placement.RANDOM_ROTATION, new Random().nextInt(1_000_000)),
                new Color(0x9B5DE5));
    }

    @Override
    public void setLayer(RandomStructures layer) {
        super.setLayer(layer);
        reset();
    }

    @Override
    public void reset() {
        loading = true;
        try {
            RandomStructuresSettings settings = layer.getSettings();
            fieldName.setText(layer.getName());
            paintPicker.setPaint(layer.getPaint());
            paintPicker.setOpacity(layer.getOpacity());
            model.load(settings.getWeights());
            spinnerSpacing.setValue(settings.spacing);
            spinnerChance.setValue(settings.chance);
            (settings.from == null ? radioAuto : (settings.relative ? radioDepth : radioRange)).setSelected(true);
            if (settings.from != null) {
                (settings.relative ? spinnerShallow : spinnerFrom).setValue(settings.from);
                (settings.relative ? spinnerDeep : spinnerTo).setValue(settings.to);
            }
            spinnerSeed.setValue((int) settings.seed);
        } finally {
            loading = false;
        }
        changed();
    }

    @Override
    public void commit() {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
        layer.setName(fieldName.getText().trim());
        layer.setSettings(createSettings());
        layer.setPaint(paintPicker.getPaint());
        layer.setOpacity(paintPicker.getOpacity());
    }

    @Override
    public ExporterSettings getSettings() {
        return new RandomStructures.Preview(new RandomStructures(fieldName.getText().trim(), createSettings(), Color.MAGENTA));
    }

    @Override
    public boolean isCommitAvailable() {
        return (! fieldName.getText().trim().isEmpty()) && (! model.weights.isEmpty());
    }

    private static final class Model extends AbstractTableModel {
        private static final String[] COLUMNS = {"", "Structure", "Share"};
        final Map<Structure, Integer> weights = new LinkedHashMap<>();
        private final List<Structure> rows = new ArrayList<>();

        void load(Map<Structure, Integer> newWeights) {
            weights.clear();
            weights.putAll(newWeights);
            rows.clear();
            ModLibrary.getGroups().values().forEach(rows::addAll);
            // Include the ones from mods which are missing, or single pieces which are not shown otherwise
            weights.keySet().forEach(s -> {
                if (! rows.contains(s)) {
                    rows.add(s);
                }
            });
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return 3;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return (column == 0) ? Boolean.class : ((column == 1) ? String.class : Integer.class);
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return (column == 0) || ((column == 2) && weights.containsKey(rows.get(row)));
        }

        @Override
        public Object getValueAt(int row, int column) {
            Structure type = rows.get(row);
            return (column == 0) ? (Object) weights.containsKey(type) : ((column == 1) ? ((type.getSource() != null) ? (type.getDisplayName() + " – " + type.getSource()) : type.getDisplayName()) : weights.get(type));
        }

        @Override
        public void setValueAt(Object value, int row, int column) {
            Structure type = rows.get(row);
            if (column == 0) {
                if (Boolean.TRUE.equals(value)) {
                    weights.put(type, 5);
                } else {
                    weights.remove(type);
                }
            } else if (value instanceof Integer) {
                weights.put(type, Math.max(1, Math.min(1000, (Integer) value)));
            }
            fireTableRowsUpdated(row, row);
        }

        private static final long serialVersionUID = 1L;
    }

    private static final long serialVersionUID = 1L;
}
