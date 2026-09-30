package de.rechnungslupe.ui;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.image.BufferedImage;
import java.io.File;

/** Entwicklungshilfe: rendert den Info-Dialog als PNG. Nicht Teil der Tests. */
public final class AboutSnapshot {

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // egal
            }
            AppPaths paths = AppPaths.fromSystem();
            AboutDialog d = new AboutDialog(null, AppInfo.detect(paths), paths);
            d.setModal(false);
            d.setVisible(true);
            BufferedImage img = new BufferedImage(d.getWidth(), d.getHeight(), BufferedImage.TYPE_INT_RGB);
            d.paint(img.getGraphics());
            try {
                ImageIO.write(img, "png", new File(args[0]));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            d.dispose();
        });
        System.exit(0);
    }
}
