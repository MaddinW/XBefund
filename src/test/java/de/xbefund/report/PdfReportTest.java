package de.xbefund.report;

import de.xbefund.AppInfo;
import de.xbefund.model.Finding;
import de.xbefund.model.Severity;
import de.xbefund.model.Source;
import de.xbefund.model.ValidationResult;
import de.xbefund.model.Verdict;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfReportTest {

    private static final AppInfo.Versions VERSIONS =
            new AppInfo.Versions("1.3.0", "2.27.0", "1.6.3", "XRechnung 3.0.2 (Stand 2026-09-02)", "1.3.16 (2026-09-02)", "2.6.0");

    @TempDir
    Path dir;

    private record Page(String text, float maxRight, float maxBottom) {
    }

    private List<Page> render(List<Finding> findings) throws Exception {
        Path pdf = dir.resolve("bericht.pdf");
        PdfReport.write(new ValidationResult(Path.of("rechnung & test.xml"), "UBL", "urn:test", false,
                Verdict.INVALID, Verdict.NOT_APPLICABLE, findings, null, null, null), VERSIONS, pdf);
        List<Page> pages = new ArrayList<>();
        try (var document = Loader.loadPDF(pdf.toFile())) {
            for (int i = 1; i <= document.getNumberOfPages(); i++) {
                float[] max = new float[2];
                var stripper = new PDFTextStripper() {
                    @Override
                    protected void processTextPosition(TextPosition t) {
                        max[0] = Math.max(max[0], t.getXDirAdj() + t.getWidthDirAdj());
                        max[1] = Math.max(max[1], t.getYDirAdj());
                        super.processTextPosition(t);
                    }
                };
                stripper.setStartPage(i);
                stripper.setEndPage(i);
                String text = stripper.getText(document).replace("\u200B", "").replaceAll("\\s+", " ");
                pages.add(new Page(text, max[0], max[1]));
            }
        }
        return pages;
    }

    @Test
    void enthaeltUrteileUmgebungBefundeUndHaftungshinweis() throws Exception {
        String text = render(List.of(new Finding(Source.KOSIT, Severity.ERROR, "BR-DE-15",
                "Text mit <Sonderzeichen> & Umlaut ä", "/Invoice[1]", "Schematron"))).get(0).text();
        for (String expected : new String[]{"Prüfbericht: rechnung & test.xml", "Gesamt: ungültig", "Mustang: ungültig",
                "KoSIT: nicht anwendbar", "Fehler: 1 · Warnungen: 0 · Hinweise: 0", "2.27.0", "1.6.3",
                "XRechnung 3.0.2 (Stand 2026-09-02)", "1.3.16 (2026-09-02)", "KoSIT (Schematron)", "BR-DE-15",
                "Text mit <Sonderzeichen> & Umlaut ä", "/Invoice[1]", AppInfo.DISCLAIMER}) {
            assertTrue(text.contains(expected), "fehlt: " + expected + "\n" + text);
        }
    }

    @Test
    void ohneBefunde() throws Exception {
        assertTrue(render(List.of()).get(0).text().contains("Keine Befunde."));
    }

    @Test
    void vieleBefundeUndLangePfadeBleibenVollstaendigImSatzspiegel() throws Exception {
        List<Finding> findings = new ArrayList<>();
        for (int i = 1; i <= 300; i++) {
            findings.add(new Finding(Source.MUSTANG, Severity.WARNING, "REGEL-" + i, "Meldung Nummer " + i,
                    "/CrossIndustryInvoice[1]/SupplyChainTradeTransaction[1]/IncludedSupplyChainTradeLineItem[" + i
                            + "]/SpecifiedLineTradeSettlement[1]/SpecifiedTradeSettlementLineMonetarySummation[1]/LineTotalAmount[1]", ""));
        }
        findings.add(new Finding(Source.KOSIT, Severity.ERROR, "R".repeat(80), "x".repeat(600), "", ""));
        // Länger als eine Seite: muss umbrechen statt abgeschnitten zu werden
        findings.add(new Finding(Source.KOSIT, Severity.ERROR, "LANG", "Wort ".repeat(3000) + "ENDEMARKE", "", ""));

        List<Page> pages = render(findings);
        String all = String.join(" ", pages.stream().map(p -> p.text()).toList());
        for (int i = 1; i <= 300; i++) {
            assertTrue(all.contains("Meldung Nummer " + i + " "), "Befund fehlt: " + i);
        }
        assertTrue(all.contains("ENDEMARKE"));
        assertTrue(pages.size() > 10, "Seiten: " + pages.size());
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            assertTrue(p.maxRight() <= 595.3f - 42f, "Seite " + (i + 1) + " läuft rechts über: " + p.maxRight());
            assertTrue(p.maxBottom() <= 841.9f - 20f, "Seite " + (i + 1) + " läuft unten über: " + p.maxBottom());
            assertTrue(p.text().contains("Seite " + (i + 1) + " von " + pages.size()));
            assertTrue(p.text().contains("Schwere Prüfer Regel Meldung"), "Tabellenkopf fehlt auf Seite " + (i + 1));
        }
        assertEquals(pages.size(), pages.stream().filter(p -> p.text().contains("Rechtsanwaltskanzlei")).count());
    }
}
