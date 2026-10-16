package de.rechnungslupe.preview;

import de.rechnungslupe.preview.InvoiceView.Block;
import de.rechnungslupe.preview.InvoiceView.Field;
import de.rechnungslupe.preview.InvoiceView.FieldBlock;
import de.rechnungslupe.preview.InvoiceView.Row;
import de.rechnungslupe.preview.InvoiceView.TableBlock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvoiceParserTest {

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = InvoiceParserTest.class.getResourceAsStream("/preview/" + name)) {
            assertNotNull(in, name);
            return in.readAllBytes();
        }
    }

    private static String field(InvoiceView view, String bt) {
        for (Block b : view.blocks()) {
            if (b instanceof FieldBlock fb) {
                for (Field f : fb.fields()) {
                    if (f.bt().equals(bt)) {
                        return f.value();
                    }
                }
            }
        }
        throw new AssertionError(bt + " nicht gefunden");
    }

    private static TableBlock table(InvoiceView view, String bg) {
        return view.blocks().stream().filter(b -> b.bg().equals(bg)).map(b -> (TableBlock) b).findFirst().orElseThrow();
    }

    /** UBL und CII beschreiben dieselbe Rechnung und müssen dieselben BT-Werte liefern. */
    @ParameterizedTest
    @ValueSource(strings = {"mini-ubl.xml", "mini-cii.xml"})
    void liestDieselbenWerteAusUblUndCii(String file) throws Exception {
        InvoiceView v = InvoiceParser.parse(resource(file));

        assertEquals("RE-2026-001", v.number());
        assertEquals("EUR", v.currency());
        assertEquals("380 – Handelsrechnung", field(v, "BT-3"));
        assertEquals("21.09.2026", field(v, "BT-2"));
        assertEquals("21.10.2026", field(v, "BT-9"));
        assertEquals("04011000-12345-03", field(v, "BT-10"));
        assertEquals("AAI", field(v, "BT-21"));
        assertEquals("Vielen Dank für Ihren Auftrag.", field(v, "BT-22"));

        assertEquals("Verkäufer GmbH", field(v, "BT-27"));
        assertEquals("Verkäufer Handel", field(v, "BT-28"));
        assertEquals("DE123456789", field(v, "BT-31"));
        assertEquals("rechnung@verkaeufer.example", field(v, "BT-34"));
        assertEquals("Hauptstraße 1", field(v, "BT-35"));
        assertEquals("Köln", field(v, "BT-37"));
        assertEquals("Erika Muster", field(v, "BT-41"));
        assertEquals("Käufer AG", field(v, "BT-44"));
        assertEquals("10115", field(v, "BT-53"));

        assertEquals("58 – SEPA-Überweisung", field(v, "BT-81"));
        assertEquals("RE-2026-001", field(v, "BT-83"));
        assertEquals("DE02120300000000202051", field(v, "BT-84"));
        assertEquals("BYLADEM1001", field(v, "BT-86"));

        assertEquals("100.00", field(v, "BT-106"));
        assertEquals("19.00", field(v, "BT-110"));
        assertEquals("119.00", field(v, "BT-112"));
        assertEquals("119.00", field(v, "BT-115"));

        TableBlock lines = table(v, "BG-25");
        assertEquals(1, lines.rows().size());
        Row line = lines.rows().get(0);
        assertEquals(java.util.List.of("1", "Schraube M8", "4", "C62", "25.00", "19", "100.00"), line.cells());
        assertTrue(line.details().stream().anyMatch(d -> d.bt().equals("BT-155") && d.value().equals("ART-4711")));
        assertTrue(line.details().stream().anyMatch(d -> d.bt().equals("BT-151") && d.value().equals("S – Normalsatz")));

        Row vat = table(v, "BG-23").rows().get(0);
        assertEquals("S – Normalsatz", vat.cells().get(0));
        assertEquals("100.00", vat.cells().get(2));
        assertEquals("19.00", vat.cells().get(3));
    }

    @Test
    void vollstaendigeRechnungHatKeineFehlendenPflichtangaben() throws Exception {
        assertEquals(java.util.List.of(), InvoiceParser.parse(resource("mini-ubl.xml")).missingMandatory());
        assertEquals(java.util.List.of(), InvoiceParser.parse(resource("mini-cii.xml")).missingMandatory());
    }

    @Test
    void erkenntFehlendePflichtangaben() throws Exception {
        // Name des Verkäufers (BT-27) und Rechnungsnummer (BT-1) entfernen
        String xml = new String(resource("mini-cii.xml"), StandardCharsets.UTF_8)
                .replace("<ram:Name>Verkäufer GmbH</ram:Name>", "")
                .replace("<ram:ID>RE-2026-001</ram:ID>", "");
        InvoiceView v = InvoiceParser.parse(xml.getBytes(StandardCharsets.UTF_8));
        assertTrue(v.missingMandatory().contains("BT-27 Name"), v.missingMandatory().toString());
        assertTrue(v.missingMandatory().contains("BT-1 Rechnungsnummer"), v.missingMandatory().toString());
        assertEquals("", v.number());
    }

    @Test
    void zeigtFehlendeUstIdAlsNichtAngegebenAberNichtAlsPflichtfehler() throws Exception {
        String xml = new String(resource("mini-ubl.xml"), StandardCharsets.UTF_8)
                .replaceAll("(?s)<cac:PartyTaxScheme>.*?</cac:PartyTaxScheme>", "");
        InvoiceView v = InvoiceParser.parse(xml.getBytes(StandardCharsets.UTF_8));
        FieldBlock seller = (FieldBlock) v.blocks().stream().filter(b -> b.bg().equals("BG-4")).findFirst().orElseThrow();
        Field vat = seller.fields().stream().filter(f -> f.bt().equals("BT-31")).findFirst().orElseThrow();
        assertEquals("", vat.value());
        assertTrue(vat.shown());
        assertFalse(vat.missing());
    }

    @Test
    void fehlendeAbschnitteWerdenAlsLeerePflichtabschnitteGezeigt() throws Exception {
        String xml = new String(resource("mini-ubl.xml"), StandardCharsets.UTF_8)
                .replaceAll("(?s)<cac:InvoiceLine>.*?</cac:InvoiceLine>", "");
        InvoiceView v = InvoiceParser.parse(xml.getBytes(StandardCharsets.UTF_8));
        assertTrue(v.missingMandatory().contains("BT-126 Pos."), v.missingMandatory().toString());
        assertEquals(1, table(v, "BG-25").rows().size());
    }

    @Test
    void lehntFremdeDokumenteMitVerstaendlicherMeldungAb() {
        var e = assertThrows(InvoiceParser.UnsupportedInvoiceException.class,
                () -> InvoiceParser.parse("<Order xmlns=\"urn:x\"/>".getBytes(StandardCharsets.UTF_8)));
        assertTrue(e.getMessage().contains("Order"), e.getMessage());
        assertThrows(InvoiceParser.UnsupportedInvoiceException.class,
                () -> InvoiceParser.parse("<a><b></a>".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void formatiertDatumUndCodes() {
        assertEquals("21.09.2026", InvoiceParser.date("20260921"));
        assertEquals("21.09.2026", InvoiceParser.date("2026-09-21"));
        assertEquals("21.09.2026", InvoiceParser.date("2026-09-21+02:00"));
        assertEquals("kein Datum", InvoiceParser.date("kein Datum"));
        assertEquals("99", InvoiceParser.format(Spec.Kind.INVOICE_TYPE, "99"));
        assertEquals("AE – Umkehrung der Steuerschuld", InvoiceParser.format(Spec.Kind.VAT_CATEGORY, "AE"));
    }

    @Test
    void htmlUndFoEnthaltenBtNummernUndSindWohlgeformt() throws Exception {
        InvoiceView v = InvoiceParser.parse(resource("mini-ubl.xml"));
        String html = PreviewHtml.render(v, "mini <ubl>.xml");
        assertTrue(html.contains("BT-27") && html.contains("Verkäufer GmbH") && html.contains("BG-25"));
        assertTrue(html.contains("mini &lt;ubl&gt;.xml"));

        String fo = PreviewPdf.buildFo(v, "mini & ubl.xml", "Rechnungslupe test");
        var f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        assertNotNull(f.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(fo.getBytes(StandardCharsets.UTF_8))));
        assertTrue(fo.contains("BT-27") && fo.contains("mini &amp; ubl.xml"));
    }

    @Test
    void schreibtEinPdf(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        InvoiceView v = InvoiceParser.parse(resource("mini-cii.xml"));
        java.nio.file.Path pdf = dir.resolve("vorschau.pdf");
        PreviewPdf.write(v, "mini-cii.xml", "Rechnungslupe test", pdf);
        byte[] head = java.nio.file.Files.readAllBytes(pdf);
        assertTrue(head.length > 1000);
        assertEquals("%PDF-", new String(head, 0, 5, StandardCharsets.ISO_8859_1));
    }

    @Test
    void trenntSehrLangeWoerter() {
        String text = "A".repeat(100);
        String escaped = PreviewPdf.esc(text);
        assertTrue(escaped.contains("​"));
        assertEquals(text, escaped.replace("​", ""));
        assertEquals("a &amp; b &lt;c&gt;", PreviewPdf.esc("a & b <c>"));
    }
}
