package de.xbefund.engine;

import de.xbefund.AppPaths;
import de.xbefund.model.Finding;
import de.xbefund.model.Severity;
import de.xbefund.model.Source;
import de.xbefund.model.ValidationResult;
import de.xbefund.model.Verdict;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Prüft eine Rechnungsdatei (PDF oder XML) mit Mustang und dem KoSIT-Validator
 * und führt die Ergebnisse zusammen.
 */
public final class InvoiceValidator {

    private final MustangEngine mustang = new MustangEngine();
    private final KositEngine kosit;

    private final List<Path> workDirs = new CopyOnWriteArrayList<>();

    public InvoiceValidator(AppPaths paths) {
        this.kosit = new KositEngine(paths);
        Runtime.getRuntime().addShutdownHook(new Thread(this::cleanUp, "aufraeumen"));
    }

    /** Löscht die temporären Arbeitsverzeichnisse (extrahiertes XML, KoSIT-Berichte). */
    private void cleanUp() {
        for (Path dir : workDirs) {
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            } catch (IOException | RuntimeException ignored) {
                // Aufräumen ist best effort
            }
        }
    }

    public ValidationResult validate(Path file) throws IOException {
        Path workDir = Files.createTempDirectory("xbefund-");
        workDirs.add(workDir);
        List<Finding> findings = new ArrayList<>();
        boolean pdf = isPdf(file);
        String syntax = "";
        String profile = "";
        Verdict mustangVerdict;
        Verdict kositVerdict = Verdict.NOT_APPLICABLE;
        String mustangReport = null;

        // 1. Mustang: PDF/A-3, ZUGFeRD/Factur-X, XML-Struktur
        try {
            MustangEngine.Outcome m = mustang.validate(file);
            findings.addAll(m.findings());
            mustangVerdict = m.valid() ? Verdict.VALID : Verdict.INVALID;
            mustangReport = m.reportXml();
            syntax = m.format() == null ? "" : m.format();
            profile = m.profile() == null ? "" : m.profile();
        } catch (RuntimeException e) {
            findings.add(new Finding(Source.XBEFUND, Severity.FATAL, "",
                    "Mustang konnte die Datei nicht prüfen: " + e, "", ""));
            mustangVerdict = Verdict.INVALID;
        }

        // 2. XML ermitteln (bei PDF: eingebettetes XML herausziehen)
        Path xml = file;
        Path extracted = null;
        if (pdf) {
            byte[] embedded = extractEmbeddedXml(file, findings);
            if (embedded == null) {
                xml = null;
            } else {
                extracted = workDir.resolve(baseName(file) + "-eingebettet.xml");
                Files.write(extracted, embedded);
                xml = extracted;
            }
        }

        // 3. KoSIT: XRechnung / EN 16931 (XSD + Schematron)
        Path kositReport = null;
        if (xml != null) {
            try {
                KositEngine.Outcome k = kosit.validate(xml, workDir.resolve("kosit"));
                kositReport = k.reportFile();
                findings.addAll(k.findings());
                if (!k.scenarioMatched() && PeppolCheck.isPeppolBilling(xml)) {
                    // Die XRechnung-Konfiguration enthält kein Peppol-Szenario; das ist kein Fehler der Rechnung.
                    findings.add(new Finding(Source.XBEFUND, Severity.INFO, PeppolCheck.RULE, PeppolCheck.MESSAGE, "", ""));
                    kositVerdict = Verdict.NOT_APPLICABLE;
                } else if (!k.scenarioMatched()) {
                    // Bei ZUGFeRD-PDF (z. B. MINIMUM/BASIC WL/EXTENDED) gibt es dafür kein KoSIT-Szenario.
                    findings.add(new Finding(Source.KOSIT, pdf ? Severity.INFO : Severity.ERROR, "",
                            "Kein KoSIT-Prüfszenario passt zu diesem Dokument (unterstützt: XRechnung und EN 16931 als UBL/CII).",
                            "", ""));
                    kositVerdict = pdf ? Verdict.NOT_APPLICABLE : Verdict.INVALID;
                } else {
                    kositVerdict = k.accepted() ? Verdict.VALID : Verdict.INVALID;
                }
            } catch (IOException | RuntimeException e) {
                findings.add(new Finding(Source.XBEFUND, Severity.FATAL, "",
                        "KoSIT-Validator konnte nicht ausgeführt werden: " + e.getMessage(), "", ""));
                kositVerdict = Verdict.INVALID;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Prüfung abgebrochen", e);
            }
        }

        // 4. Eigene Regeln (§ 14 UStG), die KoSIT nicht abdeckt
        if (xml != null) {
            findings.addAll(ServiceDateCheck.check(xml));
        }

        boolean valid = mustangVerdict != Verdict.INVALID && kositVerdict != Verdict.INVALID;
        String format = !pdf && !hasXmlRoot(file) ? "kein lesbares XML" : describeFormat(pdf, xml != null, syntax);
        return new ValidationResult(file, format, profile, valid, mustangVerdict, kositVerdict,
                List.copyOf(findings), extracted, kositReport, mustangReport);
    }

    /** Prüft nur, ob ein Wurzelelement gelesen werden kann (keine vollständige Wohlgeformtheitsprüfung). */
    private static boolean hasXmlRoot(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            var factory = javax.xml.stream.XMLInputFactory.newInstance();
            factory.setProperty(javax.xml.stream.XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(javax.xml.stream.XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            var reader = factory.createXMLStreamReader(in);
            try {
                while (reader.hasNext()) {
                    if (reader.next() == javax.xml.stream.XMLStreamConstants.START_ELEMENT) {
                        return true;
                    }
                }
                return false;
            } finally {
                reader.close();
            }
        } catch (Exception e) {
            return false;
        }
    }

    private static String describeFormat(boolean pdf, boolean hasXml, String syntax) {
        if (pdf) {
            return hasXml ? "PDF mit eingebettetem XML (" + syntax + ")" : "PDF ohne Rechnungs-XML";
        }
        return syntax.isBlank() ? "XML" : syntax;
    }

    private static byte[] extractEmbeddedXml(Path pdf, List<Finding> findings) {
        try {
            ZUGFeRDImporter importer = new ZUGFeRDImporter(pdf.toString());
            String xml = importer.getUTF8();
            if (xml == null || xml.isBlank()) {
                findings.add(new Finding(Source.XBEFUND, Severity.ERROR, "",
                        "Die PDF enthält kein eingebettetes Rechnungs-XML (kein ZUGFeRD/Factur-X).", "", "pdf"));
                return null;
            }
            return xml.getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            findings.add(new Finding(Source.XBEFUND, Severity.ERROR, "",
                    "Das eingebettete XML konnte nicht gelesen werden: " + e, "", "pdf"));
            return null;
        }
    }

    private static boolean isPdf(Path file) throws IOException {
        if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return true;
        }
        try (InputStream in = Files.newInputStream(file)) {
            return new String(in.readNBytes(5), StandardCharsets.ISO_8859_1).equals("%PDF-");
        }
    }

    private static String baseName(Path file) {
        return file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
    }
}
