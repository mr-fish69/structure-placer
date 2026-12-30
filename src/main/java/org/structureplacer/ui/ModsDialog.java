package org.structureplacer.ui;

import org.structureplacer.mods.ModLibrary;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.util.List;

/** The list of mods and datapacks to take structures from. */
final class ModsDialog extends JDialog {
    private final DefaultListModel<ModLibrary.Entry> model = new DefaultListModel<>();
    private final JList<ModLibrary.Entry> list = new JList<>(model);
    private final JButton buttonRemove = new JButton("Remove");

    ModsDialog(Window parent) {
        super(parent, "Mods and datapacks", ModalityType.APPLICATION_MODAL);
        refresh();
        list.setVisibleRowCount(10);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, describe((ModLibrary.Entry) value), index, isSelected, cellHasFocus);
                setToolTipText(((ModLibrary.Entry) value).file.getAbsolutePath());
                if ((((ModLibrary.Entry) value).problem != null) && (! isSelected)) {
                    setForeground(new Color(0xC04000));
                }
                return this;
            }

            private static final long serialVersionUID = 1L;
        });
        list.addListSelectionListener(e -> buttonRemove.setEnabled(! list.isSelectionEmpty()));
        buttonRemove.setEnabled(false);

        JLabel label = new JLabel("<html><body style='width: 330px'>Add the jar of a mod, or the zip of a datapack, to use the structures in it. "
                + "The mod has to be installed in Minecraft too if its structures use its own blocks.</body></html>");
        JCheckBox checkPieces = new JCheckBox("Also list every building piece by itself", ModLibrary.isShowPieces());
        checkPieces.setToolTipText("Mods without complete structures always have their pieces listed");
        checkPieces.addActionListener(e -> ModLibrary.setShowPieces(checkPieces.isSelected()));
        JButton buttonAdd = new JButton("Add..."), buttonClose = new JButton("Close");
        buttonAdd.addActionListener(e -> add());
        buttonRemove.addActionListener(e -> {
            ModLibrary.remove(list.getSelectedValuesList());
            refresh();
        });
        buttonClose.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        buttons.add(buttonAdd);
        buttons.add(buttonRemove);
        buttons.add(buttonClose);
        JPanel south = new JPanel(new BorderLayout());
        south.add(checkPieces, BorderLayout.NORTH);
        south.add(buttons, BorderLayout.SOUTH);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
        content.add(label, BorderLayout.NORTH);
        JScrollPane scrollPane = new JScrollPane(list);
        scrollPane.setPreferredSize(new Dimension(460, 180));
        content.add(scrollPane, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(buttonClose);
        pack();
        setLocationRelativeTo(parent);
    }

    private void refresh() {
        model.clear();
        ModLibrary.getEntries().forEach(model::addElement);
    }

    private static String describe(ModLibrary.Entry entry) {
        if (entry.problem != null) {
            return entry.file.getName() + ": " + entry.problem;
        }
        int structures = entry.getStructureCount(), pieces = entry.getPieceCount();
        return entry.files.name + ": " + ((structures > 0) ? (structures + ((structures == 1) ? " structure" : " structures") + ", ") : "no complete structures, ")
                + pieces + " single pieces";
    }

    private void add() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select mods and datapacks");
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileFilter(new FileNameExtensionFilter("Mods and datapacks (*.jar, *.zip)", "jar", "zip"));
        List<ModLibrary.Entry> entries = ModLibrary.getEntries();
        File start = entries.isEmpty()
                ? new File((System.getenv("APPDATA") != null) ? System.getenv("APPDATA") : System.getProperty("user.home"), ".minecraft/mods")
                : entries.get(entries.size() - 1).file.getParentFile();
        if ((start != null) && start.isDirectory()) {
            chooser.setCurrentDirectory(start);
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        StringBuilder problems = new StringBuilder();
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            for (File file: chooser.getSelectedFiles()) {
                try {
                    ModLibrary.add(file.getAbsoluteFile());
                } catch (IOException | RuntimeException e) {
                    problems.append(e.getMessage()).append("\n\n");
                }
            }
        } finally {
            setCursor(null);
        }
        refresh();
        if (problems.length() > 0) {
            JOptionPane.showMessageDialog(this, problems.toString().trim(), "Mods and datapacks", JOptionPane.WARNING_MESSAGE);
        }
    }

    private static final long serialVersionUID = 1L;
}
