package de.xbefund.ui;

import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReportFormatTest {

    @Test
    void endungBestimmtDenDateityp() {
        assertEquals(ReportFormat.PDF, ReportFormat.of("Bericht.PDF"));
        assertEquals(ReportFormat.HTML, ReportFormat.of("Bericht.htm"));
        assertNull(ReportFormat.of("RE.2026"));
    }

    @Test
    void fehlendeEndungWirdErgaenztEingegebeneBleibt() {
        assertEquals(new File("RE.2026.pdf"), ReportFormat.PDF.complete(new File("RE.2026")));
        assertEquals(new File("RE.html"), ReportFormat.HTML.complete(new File("RE")));
        assertEquals(new File("RE.html"), ReportFormat.PDF.complete(new File("RE.html")));
    }

    @Test
    void wechselDesDateitypsTauschtDieEndung() {
        assertEquals("RE-Pruefbericht.html", ReportFormat.HTML.rename("RE-Pruefbericht.pdf"));
        assertEquals("RE-Pruefbericht.pdf", ReportFormat.PDF.rename("RE-Pruefbericht.htm"));
        assertEquals("RE.2026.html", ReportFormat.HTML.rename("RE.2026"));
    }
}
