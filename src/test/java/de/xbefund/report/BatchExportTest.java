package de.xbefund.report;

import de.xbefund.AppInfo;
import de.xbefund.model.ValidationResult;
import de.xbefund.model.Verdict;
import de.xbefund.preview.InvoiceParser;
import de.xbefund.preview.InvoiceView;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class BatchExportTest {
    @TempDir Path directory;
    static final AppInfo.Versions VERSIONS = new AppInfo.Versions("test", "test", "test", "test", "test", "test");

    static BatchExport.Item item(String name) throws Exception {
        try (var xml = BatchExportTest.class.getResourceAsStream("/preview/mini-ubl.xml")) {
            var result = new ValidationResult(Path.of(name), "UBL", "", true, Verdict.VALID, Verdict.VALID,
                    List.of(), null, null, "");
            return new BatchExport.Item(Path.of(name), result, InvoiceParser.parse(xml.readAllBytes()), null, null);
        }
    }

    private BatchExport.Summary write(BatchExport.Item... items) throws Exception {
        return BatchExport.write(List.of(items), directory, VERSIONS, text -> { });
    }

    @Test void eineAuswahlErzeugtPdfBerichtUndPdfVorschau() throws Exception {
        var invoice = item("Rechnung_4711.xml");
        var summary = write(invoice);
        assertEquals(1, summary.selected());
        assertEquals(1, summary.successful());
        assertEquals(0, summary.failed());
        try (var pdf = Loader.loadPDF(directory.resolve("Rechnung_4711_Pruefbericht.pdf").toFile())) {
            assertTrue(new PDFTextStripper().getText(pdf).contains("Prüfbericht: Rechnung_4711.xml"));
        }
        try (var pdf = Loader.loadPDF(directory.resolve("Rechnung_4711_Vorschau.pdf").toFile())) {
            assertTrue(new PDFTextStripper().getText(pdf).contains("RE-2026-001"));
        }
    }

    @Test void mehrereAusgewaehlteRechnungenErhaltenJeZweiDateien() throws Exception {
        var summary = write(item("eins.xml"), item("zwei.pdf"), item("drei.xml"));
        assertEquals(3, summary.successful());
        assertEquals(6, summary.files().size());
        assertTrue(Files.exists(directory.resolve("zwei_Pruefbericht.pdf")));
        assertTrue(Files.exists(directory.resolve("drei_Vorschau.pdf")));
    }

    @Test void vorhandeneDateienUndDoppelteBasisnamenWerdenNieUeberschrieben() throws Exception {
        Files.writeString(directory.resolve("RE_Pruefbericht.pdf"), "unverändert");
        Files.writeString(directory.resolve("re_vorschau.PDF"), "unverändert");
        var summary = write(item("RE.xml"), item("RE.pdf"));
        assertEquals(2, summary.successful());
        assertEquals("unverändert", Files.readString(directory.resolve("RE_Pruefbericht.pdf")));
        assertEquals("unverändert", Files.readString(directory.resolve("re_vorschau.PDF")));
        assertTrue(Files.exists(directory.resolve("RE_Pruefbericht_2.pdf")));
        assertTrue(Files.exists(directory.resolve("RE_Pruefbericht_3.pdf")));
        assertTrue(Files.exists(directory.resolve("RE_Vorschau_2.pdf")));
        assertTrue(Files.exists(directory.resolve("RE_Vorschau_3.pdf")));
    }

    @Test void unicodeNormalisierungVerhindertWeitereNamenskollisionen() throws Exception {
        String decomposed = Normalizer.normalize("Köln_Pruefbericht.pdf", Normalizer.Form.NFD);
        Files.writeString(directory.resolve(decomposed), "bestehend");
        var summary = write(item("Köln.xml"));
        assertEquals(1, summary.successful());
        assertTrue(Files.exists(directory.resolve("Köln_Pruefbericht_2.pdf")));
        assertEquals("bestehend", Files.readString(directory.resolve(decomposed)));
    }

    @Test void dateinamenSindLesbarUndPlattformneutral() {
        assertEquals("Rechnung_4711__", BatchExport.safeBase(" Rechnung:4711?*.xml"));
        assertEquals("_CON", BatchExport.safeBase("CON.xml"));
        assertEquals("Rechnung", BatchExport.safeBase("... .xml"));
        assertEquals("Köln", BatchExport.safeBase("Köln. .xml"));
        String name = BatchExport.safeBase("Ä".repeat(200) + ".xml");
        assertTrue(name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 120);
        assertFalse(name.endsWith("�"));
        assertFalse(BatchExport.safeBase("a\\b:c*?\"<>|\n.xml").matches(".*[\\\\/:*?\"<>|\\n].*"));
    }

    @Test void fehlendeVorschauLaesstBerichtUndAndereRechnungenUnberuehrt() throws Exception {
        var bad = item("ohne-vorschau.xml");
        var summary = write(item("vorher.xml"), new BatchExport.Item(bad.file(), bad.result(), null, null, "Kein Rechnungs-XML"), item("nachher.xml"));
        assertEquals(3, summary.selected());
        assertEquals(2, summary.successful());
        assertEquals(1, summary.failed());
        assertEquals(5, summary.files().size());
        assertEquals("ohne-vorschau.xml", summary.failures().get(0).file());
        assertTrue(summary.message().contains("Kein Rechnungs-XML"));
        assertTrue(Files.exists(directory.resolve("nachher_Vorschau.pdf")));
    }

    @Test void fehlerBeimPdfSchreibenWirdIsoliertUndUnvollstaendigeDateiEntfernt() throws Exception {
        var bad = item("kaputt.xml");
        var invalidView = new InvoiceView("UBL", "", "", "EUR", null);
        var summary = write(new BatchExport.Item(bad.file(), bad.result(), invalidView, null, null), item("gut.xml"));
        assertEquals(1, summary.failed());
        assertEquals(1, summary.successful());
        assertFalse(Files.exists(directory.resolve("kaputt_Vorschau.pdf")));
        assertTrue(Files.exists(directory.resolve("kaputt_Pruefbericht.pdf")));
        assertTrue(Files.exists(directory.resolve("gut_Vorschau.pdf")));
        try (var files = Files.list(directory)) { assertEquals(3, files.count(), "Keine temporären oder unvollständigen Dateien"); }
    }

    @Test void gescheitertePruefungWirdAlsRechnungsfehlerGezaehlt() throws Exception {
        var summary = write(new BatchExport.Item(Path.of("nicht-lesbar.xml"), null, null, "Zugriff verweigert", null), item("gut.xml"));
        assertEquals(1, summary.failed());
        assertEquals(1, summary.successful());
        assertTrue(summary.message().contains("Zugriff verweigert"));
        assertEquals(2, summary.files().size());
    }

    @Test void paralleleAusgabenReservierenVerschiedeneDateinamen() throws Exception {
        var invoice = item("parallel.xml");
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<BatchExport.Summary> job = () -> BatchExport.write(List.of(invoice), directory, VERSIONS, text -> { });
            var results = executor.invokeAll(List.of(job, job));
            assertEquals(1, results.get(0).get().successful());
            assertEquals(1, results.get(1).get().successful());
            try (var files = Files.list(directory)) { assertEquals(4, files.count()); }
        }
    }

    @Test void ungueltigerZielordnerWirdVorDemSchreibenErkannt() throws Exception {
        Path file = Files.writeString(directory.resolve("datei"), "bestehend");
        assertThrows(java.io.IOException.class, () -> BatchExport.write(List.of(item("eins.xml")), file, VERSIONS, text -> { }));
        assertEquals("bestehend", Files.readString(file));
    }
}
