package de.xbefund;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Name und Versionen der Prüfer. Die Versionen werden aus den tatsächlich eingesetzten Dateien gelesen. */
public final class AppInfo {

    public static final String NAME = "XBefund";
    public static final String SLOGAN = "Der Röntgenblick für E-Rechnungen.";
    public static final String AUTHOR = "Martin Weber";
    public static final String URL = "https://github.com/MaddinW/XBefund";
    public static final String LICENSE = "Apache License 2.0";
    /** Kurzfassung für das Hauptfenster. */
    public static final String DISCLAIMER_SHORT = "Technische Validierung, keine Steuer- oder Rechtsberatung. Alle Ergebnisse ohne Gewähr.";
    /** Vollständiger Hinweis für Info-Dialog, Berichte, PDF und Konsole. */
    public static final String DISCLAIMER = DISCLAIMER_SHORT
            + " Wenden Sie sich im Zweifel an eine Steuerberatung oder Rechtsanwaltskanzlei.";
    private static final String UNKNOWN = "unbekannt";

    /**
     * @param app     Version von XBefund (in der Entwicklung "dev")
     * @param mustang Mustang-Bibliothek, z. B. "2.26.0"
     * @param kosit   KoSIT-Validator, z. B. "1.6.3"
     * @param config  XRechnung-Prüfkonfiguration, z. B. "XRechnung 3.0.2 (Stand 2026-09-02)"
     * @param en16931Schematron   Version der CEN-Schematron-Regeln (EN 16931) in der Konfiguration
     * @param xrechnungSchematron Version der XRechnung-Schematron-Regeln in der Konfiguration
     */
    public record Versions(String app, String mustang, String kosit, String config,
                           String en16931Schematron, String xrechnungSchematron) {

        /** Eine Zeile für Statusleiste und Bericht. */
        public String summary() {
            return "Mustang " + mustang + " · KoSIT Validator " + kosit + " · Konfiguration " + config;
        }
    }

    private AppInfo() {
    }

    private static final Pattern EN16931_SCH =
            Pattern.compile("CEN Schematron rules of \\S+\\s+in version ([\\w.-]+)(?:\\s+from ([\\d-]+))?");
    private static final Pattern XRECHNUNG_SCH = Pattern.compile("Schematron Rules version ([\\w.-]+) for XRechnung");

    public static Versions detect(AppPaths paths) {
        Element scenarios = readScenarios(paths);
        String description = scenarios == null ? "" : childText(scenarios, "description").replaceAll("\\s+", " ");
        return new Versions(
                classpathVersion("/META-INF/maven/de.xbefund/xbefund/pom.properties", "version", "dev"),
                classpathVersion("/META-INF/maven/org.mustangproject/library/pom.properties", "version", UNKNOWN),
                kositVersion(paths),
                configVersion(scenarios),
                en16931Version(description),
                match(XRECHNUNG_SCH, description));
    }

    private static String en16931Version(String description) {
        Matcher m = EN16931_SCH.matcher(description);
        if (!m.find()) {
            return UNKNOWN;
        }
        return m.group(2) == null ? m.group(1) : m.group(1) + " (" + m.group(2) + ")";
    }

    private static String match(Pattern p, String text) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group(1) : UNKNOWN;
    }

    private static String classpathVersion(String resource, String key, String fallback) {
        try (InputStream in = AppInfo.class.getResourceAsStream(resource)) {
            if (in == null) {
                return fallback;
            }
            Properties p = new Properties();
            p.load(in);
            return p.getProperty(key, fallback);
        } catch (IOException e) {
            return fallback;
        }
    }

    private static String kositVersion(AppPaths paths) {
        try (JarFile jar = new JarFile(paths.kositJar().toFile())) {
            var entry = jar.getEntry("app-info.properties");
            if (entry == null) {
                return UNKNOWN;
            }
            try (InputStream in = jar.getInputStream(entry)) {
                Properties p = new Properties();
                p.load(in);
                return p.getProperty("project_version", UNKNOWN);
            }
        } catch (IOException | RuntimeException e) {
            return UNKNOWN;
        }
    }

    private static Element readScenarios(AppPaths paths) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = f.newDocumentBuilder().parse(paths.scenarios().toFile());
            return doc.getDocumentElement();
        } catch (Exception e) {
            return null;
        }
    }

    private static String configVersion(Element scenarios) {
        if (scenarios == null) {
            return UNKNOWN;
        }
        String name = childText(scenarios, "name").replaceFirst("^Validator Configuration\\s*", "");
        String date = childText(scenarios, "date");
        if (name.isBlank()) {
            return UNKNOWN;
        }
        return date.isBlank() ? name : name + " (Stand " + date + ")";
    }

    private static String childText(Element parent, String localName) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && localName.equals(e.getLocalName())) {
                return e.getTextContent().trim();
            }
        }
        return "";
    }
}
