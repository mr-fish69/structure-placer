package org.structureplacer.world;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.HashMap;
import java.util.Map;

/** Tells the user about structures which could not be placed, without interrupting the export. */
final class Problems {
    private static final Logger logger = LoggerFactory.getLogger(Problems.class);
    private static final Map<String, Long> REPORTED = new HashMap<>();

    private Problems() {
    }

    static void report(String message) {
        synchronized (REPORTED) {
            // Every region runs into the same problem, so only mention it once per export
            Long previous = REPORTED.get(message);
            long now = System.currentTimeMillis();
            REPORTED.put(message, now);
            if ((previous != null) && (now - previous < 120_000)) {
                return;
            }
        }
        logger.warn(message);
        if (! GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null, "<html><body style='width: 300px'>" + message + "</body></html>",
                    "Structure Placer", JOptionPane.WARNING_MESSAGE));
        }
    }
}
