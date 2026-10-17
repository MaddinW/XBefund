package de.rechnungslupe.ui;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.image.BufferedImage;
import java.io.File;

/** Entwicklungshilfe: öffnet den Update-Dialog, wartet auf die Abfrage und speichert ein PNG. Nicht Teil der Tests. */
public final class UpdateSnapshot {

    public static void main(String[] args) throws Exception {
        UpdateDialog[] holder = new UpdateDialog[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // egal
            }
            AppPaths paths = AppPaths.fromSystem();
            holder[0] = new UpdateDialog(null, AppInfo.detect(paths), paths);
            holder[0].setVisible(true);
            holder[0].start();
        });
        Thread.sleep(Long.getLong("wait", 20000));
        SwingUtilities.invokeAndWait(() -> {
            UpdateDialog d = holder[0];
            BufferedImage img = new BufferedImage(d.getWidth(), d.getHeight(), BufferedImage.TYPE_INT_RGB);
            d.paint(img.getGraphics());
            try {
                ImageIO.write(img, "png", new File(args[0]));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        System.exit(0);
    }
}
