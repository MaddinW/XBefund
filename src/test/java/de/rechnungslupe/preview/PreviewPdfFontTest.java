package de.rechnungslupe.preview;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class PreviewPdfFontTest {
    @Test
    void bettetFesteRegularUndBoldSchriftenMitUnicodeEin(@TempDir Path dir) throws Exception {
        InvoiceView original;
        try (var xml = getClass().getResourceAsStream("/preview/mini-cii.xml")) {
            original = InvoiceParser.parse(xml.readAllBytes());
        }
        String number = "ÄÖÜ äöü ß € Ελληνικά Кириллица";
        var view = new InvoiceView(original.syntax(), number, original.kind(), original.currency(), original.blocks());
        Path pdf = dir.resolve("fonts.pdf");
        PreviewPdf.write(view, "fonts.xml", "Test", pdf);
        try (var document = Loader.loadPDF(pdf.toFile())) {
            assertTrue(new PDFTextStripper().getText(document).contains(number));
            var names = new HashSet<String>();
            for (var page : document.getPages()) {
                for (var key : page.getResources().getFontNames()) {
                    var font = page.getResources().getFont(key);
                    assertTrue(font.isEmbedded(), font.getName());
                    assertTrue(font.getName().contains("NotoSans"), font.getName());
                    names.add(font.getName());
                }
            }
            assertTrue(names.stream().anyMatch(n -> n.contains("Bold")), names.toString());
            assertTrue(names.stream().anyMatch(n -> n.contains("Regular")), names.toString());
        }
    }
}
