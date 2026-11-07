package de.rechnungslupe.ui;

import org.xml.sax.Attributes;
import org.xml.sax.Locator;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.parsers.SAXParserFactory;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ordnet Fundstellen wie /Invoice[1]/AccountingSupplierParty[1] der Zeile im XML-Text zu.
 * Präfixe und Namespaces werden ignoriert, es zählen lokale Namen und die Position unter Geschwistern.
 */
final class XmlLineIndex {

    private static final Pattern SEGMENT = Pattern.compile("^(?:[\\w.-]+:)?([\\w.-]+)(?:\\[(\\d+)])?.*$");

    private final Map<String, Integer> lines;

    private XmlLineIndex(Map<String, Integer> lines) {
        this.lines = lines;
    }

    /** Liefert einen leeren Index, wenn der Text kein wohlgeformtes XML ist. */
    static XmlLineIndex build(String xml) {
        Map<String, Integer> lines = new HashMap<>();
        try {
            SAXParserFactory f = SAXParserFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.newSAXParser().parse(new org.xml.sax.InputSource(new StringReader(xml)), new Handler(lines));
        } catch (Exception ignored) {
            // Was bis zum Fehler indexiert wurde, bleibt nutzbar.
        }
        return new XmlLineIndex(lines);
    }

    /** Zeile (1-basiert) der Fundstelle; bei unbekannter Stelle die des nächsten bekannten Vorfahren. */
    OptionalInt lineFor(String location) {
        if (location == null || location.isBlank() || lines.isEmpty()) {
            return OptionalInt.empty();
        }
        Deque<String> segments = new ArrayDeque<>();
        for (String raw : location.split("/")) {
            if (raw.isBlank() || raw.startsWith("@") || raw.startsWith("text(")) {
                continue;
            }
            Matcher m = SEGMENT.matcher(raw);
            if (m.matches()) {
                segments.addLast(m.group(1) + "[" + (m.group(2) == null ? "1" : m.group(2)) + "]");
            }
        }
        while (!segments.isEmpty()) {
            Integer line = lines.get("/" + String.join("/", segments));
            if (line != null) {
                return OptionalInt.of(line);
            }
            segments.removeLast();
        }
        return OptionalInt.empty();
    }

    private static final class Handler extends DefaultHandler {
        private final Map<String, Integer> lines;
        private final Deque<Map<String, Integer>> counters = new ArrayDeque<>();
        private final Deque<String> paths = new ArrayDeque<>();
        private Locator locator;

        Handler(Map<String, Integer> lines) {
            this.lines = lines;
            counters.push(new HashMap<>());
            paths.push("");
        }

        @Override
        public void setDocumentLocator(Locator locator) {
            this.locator = locator;
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes atts) {
            String name = localName == null || localName.isEmpty() ? qName.replaceFirst("^.*:", "") : localName;
            int n = counters.peek().merge(name, 1, (previous, increment) -> previous + increment);
            String path = paths.peek() + "/" + name + "[" + n + "]";
            lines.put(path, locator == null ? 1 : locator.getLineNumber());
            paths.push(path);
            counters.push(new HashMap<>());
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            counters.pop();
            paths.pop();
        }
    }
}
