package de.rechnungslupe.preview;

import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Holt das Rechnungs-XML aus einer XML-Datei oder aus dem eingebetteten XML einer ZUGFeRD-/Factur-X-PDF. */
public final class InvoiceSource {

    private InvoiceSource() {
    }

    public static byte[] xmlBytes(Path file) throws IOException {
        if (!isPdf(file)) {
            return Files.readAllBytes(file);
        }
        String xml;
        try {
            xml = new ZUGFeRDImporter(file.toString()).getUTF8();
        } catch (RuntimeException e) {
            throw new IOException("Das eingebettete XML konnte nicht gelesen werden: " + e, e);
        }
        if (xml == null || xml.isBlank()) {
            throw new IOException("Die PDF enthält kein eingebettetes Rechnungs-XML (kein ZUGFeRD/Factur-X).");
        }
        return xml.getBytes(StandardCharsets.UTF_8);
    }

    private static boolean isPdf(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return new String(in.readNBytes(5), StandardCharsets.ISO_8859_1).equals("%PDF-");
        }
    }
}
