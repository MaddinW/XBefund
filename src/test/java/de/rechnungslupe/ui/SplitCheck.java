package de.rechnungslupe.ui;

import de.rechnungslupe.AppPaths;

import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.io.File;
import java.util.Arrays;

/**
 * Entwicklungshilfe: prüft, wie weit sich der Trenner zwischen Dateiliste und Ergebnis ziehen lässt,
 * nachdem Dateien geladen wurden. Nicht Teil der Tests.
 */
public final class SplitCheck {

    public static void main(String[] args) throws Exception {
        MainWindow[] w = new MainWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            w[0] = new MainWindow(AppPaths.fromSystem());
            w[0].setVisible(true);
            w[0].addFiles(Arrays.stream(args).map(File::new).toList());
        });
        Thread.sleep(Long.getLong("wait", 12000));
        SwingUtilities.invokeAndWait(() -> {
            JSplitPane sp = w[0].horizontalSplit();
            BasicSplitPaneUI ui = (BasicSplitPaneUI) sp.getUI();
            System.out.printf("Fensterbreite=%d  Trenner=%d  min=%d  max=%d  rechts.minBreite=%d%n",
                    w[0].getWidth(), sp.getDividerLocation(), ui.getMinimumDividerLocation(sp),
                    ui.getMaximumDividerLocation(sp), sp.getRightComponent().getMinimumSize().width);
        });
        System.exit(0);
    }
}
