package de.rechnungslupe.engine;

import de.rechnungslupe.AppPaths;
import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.Source;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Prüft XRechnung/EN 16931 mit dem KoSIT-Validator. Der Validator läuft als eigener
 * Prozess, weil er eigene Saxon-/XML-Bibliotheken mitbringt, die mit denen von Mustang
 * kollidieren könnten.
 */
public final class KositEngine {

    private static final String NS_REP = "http://www.xoev.de/de/validator/varl/1";
    private static final long TIMEOUT_SECONDS = 120;

    public record Outcome(boolean scenarioMatched, boolean accepted, String scenarioName, List<Finding> findings,
                          Path reportFile, String processLog) {
    }

    private static final int MAX_DAEMON_FAILURES = 2;

    private final AppPaths paths;
    private final KositDaemon daemon;
    private final AtomicInteger daemonFailures = new AtomicInteger();

    public KositEngine(AppPaths paths) {
        this.paths = paths;
        this.daemon = new KositDaemon(paths);
    }

    /**
     * Prüft über den Dauerbetrieb-Dienst; fällt auf einen Einzelaufruf zurück, wenn der Dienst nicht
     * startet oder antwortet. Nach mehreren Fehlschlägen wird der Dienst für diese Sitzung nicht mehr versucht.
     */
    public Outcome validate(Path xmlFile, Path outDir) throws IOException, InterruptedException {
        xmlFile = xmlFile.toAbsolutePath().normalize();
        outDir = outDir.toAbsolutePath().normalize();
        Files.createDirectories(outDir);

        if (daemonFailures.get() < MAX_DAEMON_FAILURES) {
            try {
                byte[] body = daemon.validate(xmlFile);
                Path report = outDir.resolve(baseName(xmlFile) + "-report.xml");
                Files.write(report, body);
                return parse(report, "Dauerbetrieb");
            } catch (IOException | RuntimeException | LinkageError e) {
                daemonFailures.incrementAndGet();
            }
        }
        return validateOneShot(xmlFile, outDir);
    }

    private static String baseName(Path file) {
        return file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
    }

    private Outcome validateOneShot(Path xmlFile, Path outDir) throws IOException, InterruptedException {
        List<String> cmd = List.of(
                paths.javaExecutable().toString(),
                "-jar", paths.kositJar().toString(),
                "-s", paths.scenarios().toString(),
                "-r", paths.xrechnungConfig().toString(),
                "-o", outDir.toString(),
                xmlFile.toString());

        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        // Der Validator fragt stdin ab (isPiped); ein sofort geschlossenes Pipe-Ende genügt.
        process.getOutputStream().close();
        String log = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("KoSIT-Validator hat nach " + TIMEOUT_SECONDS + " s nicht geantwortet");
        }

        Path report = outDir.resolve(baseName(xmlFile) + "-report.xml");
        if (!Files.isRegularFile(report)) {
            throw new IOException("KoSIT-Validator hat keinen Bericht erzeugt (Exit " + process.exitValue() + "):\n" + log);
        }
        return parse(report, log);
    }

    static Outcome parse(Path report, String log) throws IOException {
        Document doc;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            doc = f.newDocumentBuilder().parse(report.toFile());
        } catch (Exception e) {
            throw new IOException("KoSIT-Bericht nicht lesbar: " + report, e);
        }

        Element root = doc.getDocumentElement();
        Element sm = firstChild(root, "scenarioMatched");
        boolean accepted = firstChild(firstChild(root, "assessment"), "accept") != null;
        String scenario = "";
        List<Finding> findings = new ArrayList<>();

        if (sm != null) {
            Element sc = firstChildAnyNs(sm, "scenario");
            Element name = sc == null ? null : firstChildAnyNs(sc, "name");
            scenario = name == null ? "" : name.getTextContent().trim();

            for (Element step : children(sm, "validationStepResult")) {
                String area = stepArea(step.getAttribute("id"));
                for (Element msg : children(step, "message")) {
                    findings.add(new Finding(
                            Source.KOSIT,
                            level(msg.getAttribute("level")),
                            msg.getAttribute("code"),
                            msg.getTextContent().replaceFirst("^\\s*\\[[^\\]]+\\]\\s*-?\\s*", "").replaceAll("\\s+", " ").trim(),
                            simplifyXPath(msg.getAttribute("xpathLocation")),
                            area));
                }
            }
        }
        return new Outcome(sm != null, accepted, scenario, findings, report, log);
    }

    private static String stepArea(String id) {
        if (id == null) {
            return "";
        }
        if (id.startsWith("val-xsd")) {
            return "XSD";
        }
        if (id.startsWith("val-sch")) {
            return "Schematron";
        }
        return id;
    }

    private static Severity level(String level) {
        return switch (level == null ? "" : level) {
            case "error" -> Severity.ERROR;
            case "warning" -> Severity.WARNING;
            default -> Severity.INFO;
        };
    }

    /** Macht aus /Q{namespace}Name[1]/... ein lesbares /Name[1]/... */
    static String simplifyXPath(String xpath) {
        return xpath == null ? "" : xpath.replaceAll("Q\\{[^}]*\\}", "");
    }

    private static Element firstChild(Node parent, String localName) {
        if (parent == null) {
            return null;
        }
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && NS_REP.equals(e.getNamespaceURI()) && localName.equals(e.getLocalName())) {
                return e;
            }
        }
        return null;
    }

    private static Element firstChildAnyNs(Node parent, String localName) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && localName.equals(e.getLocalName())) {
                return e;
            }
        }
        return null;
    }

    private static List<Element> children(Node parent, String localName) {
        List<Element> out = new ArrayList<>();
        NodeList list = parent.getChildNodes();
        for (int i = 0; i < list.getLength(); i++) {
            if (list.item(i) instanceof Element e && NS_REP.equals(e.getNamespaceURI()) && localName.equals(e.getLocalName())) {
                out.add(e);
            }
        }
        return out;
    }
}
