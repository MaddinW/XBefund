package de.rechnungslupe.regression;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;
import de.rechnungslupe.engine.InvoiceValidator;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.Source;
import de.rechnungslupe.preview.Attachments;
import de.rechnungslupe.preview.InvoiceParser;
import de.rechnungslupe.preview.InvoiceSource;
import de.rechnungslupe.preview.PreviewPdf;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import java.nio.file.Files;
import java.nio.file.Path;

/** Lokaler Integrationstest: Produktionsklassen, Regeln und Runtime kommen aus dem Bundle. */
public final class BundleSmoke {
    public static void main(String[] args) throws Exception {
        if (args.length < 2) throw new IllegalArgumentException("BundleSmoke <Ausgabeordner> <Rechnung> ...");
        var paths = AppPaths.fromSystem();
        if (paths.checkInstallation() != null) throw new IllegalStateException(paths.checkInstallation());
        var versions = AppInfo.detect(paths);
        System.out.println("app=" + versions.app() + " java=" + System.getProperty("java.home") + " home=" + paths.home());
        var validator = new InvoiceValidator(paths);
        Path output = Path.of(args[0]);
        Files.createDirectories(output);
        int failures = 0;
        int attachments = 0;
        int embeddedInvoices = 0;
        for (int i = 1; i < args.length; i++) {
            Path input = Path.of(args[i]);
            try {
                var result = validator.validate(input);
                if (result.findings().stream().anyMatch(f -> f.source() == Source.RECHNUNGSLUPE && f.severity() == Severity.FATAL)) {
                    throw new IllegalStateException("Technischer Validierungsfehler: " + result.findings());
                }
                if (result.extractedXml() != null) embeddedInvoices++;
                byte[] xml = InvoiceSource.xmlBytes(input);
                var view = InvoiceParser.parse(xml);
                var items = Attachments.parse(xml);
                for (var item : items) {
                    if (item.error() != null) throw new IllegalStateException(item.error());
                    if (item.isPdf()) {
                        try (var pdf = Loader.loadPDF(item.data())) {
                            new PDFRenderer(pdf).renderImage(0, 0.3f);
                        }
                    }
                }
                attachments += items.size();
                Path pdf = output.resolve(i + "-" + input.getFileName() + "-preview.pdf");
                PreviewPdf.write(view, input.getFileName().toString(), AppInfo.NAME + " " + versions.app(), pdf);
                try (var document = Loader.loadPDF(pdf.toFile())) {
                    if (!new PDFTextStripper().getText(document).contains(view.number())) {
                        throw new IllegalStateException("Rechnungsnummer fehlt in PDF");
                    }
                    for (var page : document.getPages()) {
                        for (var key : page.getResources().getFontNames()) {
                            var font = page.getResources().getFont(key);
                            if (!font.isEmbedded() || !font.getName().contains("NotoSans")) {
                                throw new IllegalStateException("Unerwartete PDF-Schrift: " + font.getName());
                            }
                        }
                    }
                    new PDFRenderer(document).renderImage(0, 0.5f);
                    System.out.printf("OK\t%s\t%s\tMustang=%s\tKoSIT=%s\tAnhänge=%d\tPDF-Seiten=%d%n",
                            input, view.syntax(), result.mustang(), result.kosit(), items.size(), document.getNumberOfPages());
                }
            } catch (Exception | LinkageError e) {
                failures++;
                System.out.println("FEHLER\t" + input + "\t" + e);
            }
        }
        if (attachments == 0 || embeddedInvoices == 0) {
            failures++;
            System.out.println("FEHLER\tTestauswahl muss mindestens einen Anhang und eine PDF mit Rechnungs-XML abdecken.");
        }
        System.out.printf("Fälle=%d; technische Fehler=%d; Anhänge=%d; PDF mit Rechnungs-XML=%d%n",
                args.length - 1, failures, attachments, embeddedInvoices);
        System.exit(failures == 0 ? 0 : 1);
    }
}
