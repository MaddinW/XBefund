package de.rechnungslupe.report;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.Source;
import de.rechnungslupe.model.ValidationResult;
import de.rechnungslupe.model.Verdict;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HtmlReportTest {

    private static final AppInfo.Versions VERSIONS =
            new AppInfo.Versions("0.1.0", "2.26.0", "1.6.3", "XRechnung 3.0.2 (Stand 2026-09-02)", "1.3.16 (2026-09-02)", "2.6.0");

    @Test
    void berichtEnthaeltPruefumgebungMitAllenVersionen() {
        ValidationResult r = new ValidationResult(Paths.get("rechnung.xml"), "UBL", "", false,
                Verdict.INVALID, Verdict.VALID,
                List.of(new Finding(Source.KOSIT, Severity.ERROR, "BR-DE-15", "Text mit <Sonderzeichen> & mehr", "/Invoice[1]", "Schematron")),
                null, null, null);
        String html = HtmlReport.build(r, VERSIONS);

        assertTrue(html.contains("<h2>Prüfumgebung</h2>"));
        for (String expected : new String[]{"<th>Mustang</th><td>2.26.0</td>", "<th>KoSIT Validator</th><td>1.6.3</td>",
                "<th>Regeln EN 16931</th><td>1.3.16 (2026-09-02)</td>", "<th>Regeln XRechnung</th><td>2.6.0</td>",
                "XRechnung 3.0.2 (Stand 2026-09-02)"}) {
            assertTrue(html.contains(expected), "fehlt: " + expected);
        }
        assertTrue(html.contains("Text mit &lt;Sonderzeichen&gt; &amp; mehr"));
        assertFalse(html.contains("<Sonderzeichen>"));
    }
}
