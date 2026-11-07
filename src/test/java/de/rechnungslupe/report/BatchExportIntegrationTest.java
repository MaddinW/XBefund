package de.rechnungslupe.report;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;
import de.rechnungslupe.engine.InvoiceValidator;
import de.rechnungslupe.preview.Attachments;
import de.rechnungslupe.preview.InvoiceParser;
import de.rechnungslupe.preview.InvoiceSource;
import org.apache.pdfbox.Loader;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BatchExportIntegrationTest {
    private static final AppPaths PATHS = AppPaths.fromSystem();
    private static final InvoiceValidator VALIDATOR = new InvoiceValidator(PATHS);
    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {
            "samples/xrechnung-testsuite/src/test/business-cases/standard/01.01a-INVOICE_ubl.xml",
            "samples/xrechnung-testsuite/src/test/business-cases/standard/01.01a-INVOICE_uncefact.xml",
            "samples/mustang/library/src/test/resources/EN16931_Einfach.pdf",
            "samples/xrechnung-testsuite/src/test/business-cases/standard/03.01a-INVOICE_ubl.xml"})
    void vorhandeneGeneratorenFunktionierenFuerRealeFormate(String filename) throws Exception {
        Path file = Path.of(filename);
        assumeTrue(Files.isRegularFile(file), "Externe Testdaten über samples.ps1 laden");
        var result = VALIDATOR.validate(file);
        assertTrue(result.valid(), result.findings().toString());
        byte[] xml = InvoiceSource.xmlBytes(file);
        var view = InvoiceParser.parse(xml);
        if (filename.endsWith(".pdf")) assertNotNull(result.extractedXml());
        if (filename.contains("03.01a")) assertEquals(1, Attachments.parse(xml).size());
        var versions = AppInfo.detect(PATHS);
        var summary = BatchExport.write(List.of(new BatchExport.Item(file, result, view, null, null)), directory, versions, text -> { });
        assertEquals(1, summary.successful());
        assertEquals(0, summary.failed());
        assertEquals(2, summary.files().size());
        for (Path output : summary.files()) {
            if (output.toString().endsWith(".html")) {
                assertEquals(HtmlReport.build(result, versions), Files.readString(output));
            } else {
                try (var document = Loader.loadPDF(output.toFile())) { assertTrue(document.getNumberOfPages() > 0); }
            }
        }
    }
}
