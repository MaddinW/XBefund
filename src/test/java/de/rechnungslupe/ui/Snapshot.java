package de.rechnungslupe.ui;

import de.rechnungslupe.AppPaths;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;

/** Entwicklungshilfe: startet das Fenster, prüft Dateien und speichert einen Screenshot. Nicht Teil der Tests. */
public final class Snapshot {

    public static void main(String[] args) throws Exception {
        File png = new File(args[0]);
        MainWindow[] holder = new MainWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                javax.swing.UIManager.setLookAndFeel(javax.swing.UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // egal
            }
            holder[0] = new MainWindow(AppPaths.fromSystem());
            holder[0].setVisible(true);
            holder[0].addFiles(Arrays.stream(args).skip(1).map(File::new).toList());
        });
        Thread.sleep(Long.getLong("wait", 15000));
        SwingUtilities.invokeAndWait(() -> holder[0].selectTab(Integer.getInteger("tab", 0)));
        Thread.sleep(800);
        SwingUtilities.invokeAndWait(() -> holder[0].scrollPreview(Double.parseDouble(System.getProperty("scroll", "0"))));
        Thread.sleep(800);
        SwingUtilities.invokeAndWait(() -> {
            MainWindow w = holder[0];
            BufferedImage img = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
            w.paint(img.getGraphics());
            try {
                ImageIO.write(img, "png", png);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        System.exit(0);
    }
}
