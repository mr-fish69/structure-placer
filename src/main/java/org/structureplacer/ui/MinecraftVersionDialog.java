package org.structureplacer.ui;

import org.structureplacer.mc.MinecraftFiles;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Lets the user choose which Minecraft version to take the structures from. */
final class MinecraftVersionDialog {
    private MinecraftVersionDialog() {
    }

    static void choose(Component parent) {
        List<Object> options = new ArrayList<>();
        for (File file: MinecraftFiles.find()) {
            options.add(new Option(file));
        }
        final String browse = "Browse for a file...";
        options.add(browse);
        Object initial = options.get(0);
        MinecraftFiles current = MinecraftFiles.get();
        for (Object option: options) {
            if ((current != null) && (option instanceof Option) && ((Option) option).file.equals(current.file)) {
                initial = option;
            }
        }
        Object choice = JOptionPane.showInputDialog(parent, "Villages, ancient cities, shipwrecks and some other structures are taken\n"
                + "from your own Minecraft installation. Choose the version you play with:", "Minecraft version", JOptionPane.QUESTION_MESSAGE, null, options.toArray(), initial);
        File file = null;
        if (choice instanceof Option) {
            file = ((Option) choice).file;
        } else if (choice != null) {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Select a Minecraft version, for instance .minecraft/versions/1.20.1/1.20.1.jar");
            chooser.setFileFilter(new FileNameExtensionFilter("Minecraft version (*.jar)", "jar"));
            File start = new File((System.getenv("APPDATA") != null) ? System.getenv("APPDATA") : System.getProperty("user.home"), ".minecraft/versions");
            if (start.isDirectory()) {
                chooser.setCurrentDirectory(start);
            }
            if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
                file = chooser.getSelectedFile();
            }
        }
        if (file != null) {
            try {
                MinecraftFiles.set(file);
            } catch (IOException | RuntimeException e) {
                JOptionPane.showMessageDialog(parent, "That file can't be used:\n" + e.getMessage(), "Minecraft version", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static final class Option {
        final File file;

        Option(File file) {
            this.file = file;
        }

        @Override
        public String toString() {
            return "Minecraft " + file.getParentFile().getName();
        }
    }
}
