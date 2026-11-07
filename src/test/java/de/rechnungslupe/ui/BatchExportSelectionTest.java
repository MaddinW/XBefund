package de.rechnungslupe.ui;

import de.rechnungslupe.report.BatchExport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JList;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BatchExportSelectionTest {
    @TempDir Path directory;

    @Test void alleGeprueftenAuswaehlenSchliesstLaufendePruefungenAus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var list = new JList<>(new String[]{"geprüft", "läuft", "ungültig", "Lesefehler"});
            list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
            InvoiceSelection.selectChecked(list, value -> !value.equals("läuft"));
            assertArrayEquals(new int[]{0, 2, 3}, list.getSelectedIndices());
            assertEquals(3, list.getSelectedValuesList().size());
        });
    }

    @Test void mehrfachauswahlUndEinzelansichtFolgenDemFokussiertenEintrag() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var list = new JList<>(new String[]{"eins", "zwei", "drei"});
            list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
            list.setSelectedIndices(new int[]{0, 2});
            assertEquals(List.of("eins", "drei"), list.getSelectedValuesList());
            assertEquals("drei", InvoiceSelection.current(list));
            list.setSelectedIndex(1);
            assertEquals("zwei", InvoiceSelection.current(list));
        });
    }

    @Test void abbruchDesEinmaligenOrdnerdialogsStartetKeineAusgabe() throws Exception {
        var calls = new AtomicInteger();
        var invoice = new BatchExport.Item(Path.of("eins.xml"), null, null, "Test", null);
        var request = BatchExportRequest.choose(List.of(invoice), () -> { calls.incrementAndGet(); return null; });
        assertTrue(request.isEmpty());
        assertEquals(1, calls.get());
        try (var files = Files.list(directory)) { assertEquals(0, files.count()); }
    }

    @Test void mehrereEintraegeFragenNurEinmalNachDemOrdnerUndBleibenEingefroren() {
        var calls = new AtomicInteger();
        var selected = new java.util.ArrayList<BatchExport.Item>();
        selected.add(new BatchExport.Item(Path.of("eins.xml"), null, null, "Test", null));
        selected.add(new BatchExport.Item(Path.of("zwei.xml"), null, null, "Test", null));
        var request = BatchExportRequest.choose(selected, () -> { calls.incrementAndGet(); return directory; }).orElseThrow();
        selected.clear();
        assertEquals(1, calls.get());
        assertEquals(2, request.items().size());
        assertEquals(directory, request.directory());
    }

    @Test void ohneAuswahlWirdKeinDialogGeoeffnet() {
        assertTrue(BatchExportRequest.choose(List.of(), () -> { fail("Kein Dialog erwartet"); return directory; }).isEmpty());
    }
}
