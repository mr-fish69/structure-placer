package org.structureplacer.ui;

import org.pepsoft.worldpainter.Dimension;
import org.structureplacer.world.PlacedStructures;
import org.structureplacer.world.Placement;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The list of all individually placed structures in a dimension. */
final class PlacedStructuresDialog extends JDialog {
    private static final String[] COLUMNS = {"Structure", "X", "Y (floor)", "Z", "Layout no."};

    private final PlaceStructureOperation operation;
    private final Dimension dimension;
    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JButton buttonEdit = new JButton("Edit..."), buttonRemove = new JButton("Remove"), buttonShow = new JButton("Show on map");
    private List<Placement> placements;

    PlacedStructuresDialog(Window parent, PlaceStructureOperation operation, Dimension dimension) {
        super(parent, "Placed structures", ModalityType.APPLICATION_MODAL);
        this.operation = operation;
        this.dimension = dimension;
        refresh();
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(200);
        table.getSelectionModel().addListSelectionListener(e -> updateControls());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if ((e.getClickCount() == 2) && (table.rowAtPoint(e.getPoint()) != -1)) {
                    edit();
                }
            }
        });
        JButton buttonAdd = new JButton("Add..."), buttonClose = new JButton("Close");
        buttonAdd.addActionListener(e -> {
            operation.addAtCoordinates(dimension, this);
            changed();
        });
        buttonEdit.addActionListener(e -> edit());
        buttonRemove.addActionListener(e -> {
            operation.change(dimension, selected(), Collections.emptyList());
            changed();
        });
        buttonShow.addActionListener(e -> {
            operation.show(selected().get(0));
            dispose();
        });
        buttonClose.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        for (JButton button: new JButton[] {buttonAdd, buttonEdit, buttonRemove, buttonShow, buttonClose}) {
            buttons.add(button);
        }
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new java.awt.Dimension(560, 300));
        scrollPane.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8), scrollPane.getBorder()));
        add(scrollPane, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(buttonClose);
        updateControls();
        pack();
        setLocationRelativeTo(parent);
    }

    private void refresh() {
        placements = PlacedStructures.get(dimension);
        model.fireTableDataChanged();
    }

    private void changed() {
        dimension.armSavePoint();
        refresh();
        updateControls();
    }

    private List<Placement> selected() {
        List<Placement> result = new ArrayList<>();
        for (int row: table.getSelectedRows()) {
            result.add(placements.get(table.convertRowIndexToModel(row)));
        }
        return result;
    }

    private void edit() {
        operation.edit(dimension, selected().get(0), this);
        changed();
    }

    private void updateControls() {
        int count = table.getSelectedRowCount();
        buttonEdit.setEnabled(count == 1);
        buttonShow.setEnabled(count == 1);
        buttonRemove.setEnabled(count > 0);
    }

    private final class Model extends AbstractTableModel {
        @Override
        public int getRowCount() {
            return (placements != null) ? placements.size() : 0;
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return (column == 0) ? String.class : Integer.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            Placement p = placements.get(row);
            switch (column) {
                case 0: return p.getType().getDisplayName();
                case 1: return p.x;
                case 2: return (p.y != null) ? p.y : (Integer) PlacedStructures.getFloorY(dimension, p);
                case 3: return p.z;
                default: return (int) p.seed;
            }
        }

        private static final long serialVersionUID = 1L;
    }

    private static final long serialVersionUID = 1L;
}
