package de.rechnungslupe.preview;

import de.rechnungslupe.preview.InvoiceView.Block;
import de.rechnungslupe.preview.InvoiceView.Column;
import de.rechnungslupe.preview.InvoiceView.Field;
import de.rechnungslupe.preview.InvoiceView.FieldBlock;
import de.rechnungslupe.preview.InvoiceView.Row;
import de.rechnungslupe.preview.InvoiceView.TableBlock;
import de.rechnungslupe.preview.Spec.F;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest eine UBL- oder CII-Rechnung und baut daraus die {@link InvoiceView}. */
public final class InvoiceParser {

    /** Die Datei ist kein lesbares UBL-/CII-Rechnungsdokument. */
    public static final class UnsupportedInvoiceException extends Exception {
        public UnsupportedInvoiceException(String message, Throwable cause) {
            super(message, cause);
        }

        public UnsupportedInvoiceException(String message) {
            super(message);
        }
    }

    private static final String NS_UBL_INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    private static final String NS_UBL_CREDIT_NOTE = "urn:oasis:names:specification:ubl:schema:xsd:CreditNote-2";
    private static final String NS_CII = "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100";

    private static final Map<String, String> PREFIXES = Map.of(
            "cac", "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2",
            "cbc", "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2",
            "rsm", NS_CII,
            "ram", "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100",
            "udt", "urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100",
            "qdt", "urn:un:unece:uncefact:data:standard:QualifiedDataType:100");

    private static final Map<String, String> INVOICE_TYPES = Map.ofEntries(
            Map.entry("326", "Teilrechnung"),
            Map.entry("380", "Handelsrechnung"),
            Map.entry("381", "Gutschrift"),
            Map.entry("384", "Rechnungskorrektur"),
            Map.entry("389", "Selbst ausgestellte Rechnung (Gutschriftverfahren)"),
            Map.entry("751", "Rechnungsinformation für Buchungszwecke"),
            Map.entry("875", "Teilrechnung (Bauleistung)"),
            Map.entry("876", "Teilschlussrechnung (Bauleistung)"),
            Map.entry("877", "Schlussrechnung (Bauleistung)"));

    private static final Map<String, String> VAT_CATEGORIES = Map.ofEntries(
            Map.entry("S", "Normalsatz"),
            Map.entry("Z", "Nullsatz"),
            Map.entry("E", "steuerbefreit"),
            Map.entry("AE", "Umkehrung der Steuerschuld"),
            Map.entry("K", "innergemeinschaftliche Lieferung"),
            Map.entry("G", "Ausfuhr"),
            Map.entry("O", "nicht steuerbar"),
            Map.entry("L", "IGIC (Kanarische Inseln)"),
            Map.entry("M", "IPSI (Ceuta/Melilla)"));

    private static final Map<String, String> PAYMENT_MEANS = Map.ofEntries(
            Map.entry("1", "nicht definiert"),
            Map.entry("10", "Barzahlung"),
            Map.entry("20", "Scheck"),
            Map.entry("30", "Überweisung"),
            Map.entry("42", "Zahlung auf Bankkonto"),
            Map.entry("48", "Kartenzahlung"),
            Map.entry("49", "Lastschrift"),
            Map.entry("54", "Kreditkarte"),
            Map.entry("55", "Debitkarte"),
            Map.entry("57", "Dauerauftrag"),
            Map.entry("58", "SEPA-Überweisung"),
            Map.entry("59", "SEPA-Lastschrift"),
            Map.entry("97", "Verrechnung"));

    private static final Pattern NOTE_PREFIX = Pattern.compile("^#([A-Z]{3})#(.*)$", Pattern.DOTALL);
    private static final Pattern DATE_COMPACT =Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})$");
    private static final Pattern DATE_ISO = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})(?:Z|[+-]\\d{2}:\\d{2})?$");

    private final Document doc;
    private final XPath xpath;
    private final Map<String, XPathExpression> compiled = new HashMap<>();

    private InvoiceParser(Document doc) {
        this.doc = doc;
        this.xpath = newXPath();
    }

    /** Baut die Vorschau aus dem Rechnungs-XML. */
    public static InvoiceView parse(byte[] xml) throws UnsupportedInvoiceException {
        Document doc;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new UnsupportedInvoiceException("Das XML ist nicht wohlgeformt und kann nicht angezeigt werden.", e);
        }
        String ns = doc.getDocumentElement().getNamespaceURI();
        String local = doc.getDocumentElement().getLocalName();
        List<Spec> specs;
        String syntax;
        if (NS_CII.equals(ns) && "CrossIndustryInvoice".equals(local)) {
            specs = CiiMapping.specs();
            syntax = "CII";
        } else if ((NS_UBL_INVOICE.equals(ns) && "Invoice".equals(local))
                || (NS_UBL_CREDIT_NOTE.equals(ns) && "CreditNote".equals(local))) {
            specs = UblMapping.specs();
            syntax = "UBL";
        } else {
            throw new UnsupportedInvoiceException("Kein UBL-Invoice/-CreditNote und keine CII-Rechnung (Wurzelelement: "
                    + local + "). Für dieses Dokument gibt es keine Vorschau.");
        }
        try {
            return new InvoiceParser(doc).build(syntax, specs);
        } catch (XPathExpressionException e) {
            throw new UnsupportedInvoiceException("Interner Fehler bei der Auswertung der Rechnung: " + e.getMessage(), e);
        }
    }

    private InvoiceView build(String syntax, List<Spec> specs) throws XPathExpressionException {
        List<Block> blocks = new ArrayList<>();
        for (Spec spec : specs) {
            blocks.addAll(evaluate(spec));
        }
        String number = valueOf(findField(blocks, "BT-1"));
        String kind = valueOf(findField(blocks, "BT-3"));
        String currency = valueOf(findField(blocks, "BT-5"));
        return new InvoiceView(syntax, number, kind, currency, List.copyOf(blocks));
    }

    private static Field findField(List<Block> blocks, String bt) {
        for (Block b : blocks) {
            if (b instanceof FieldBlock fb) {
                for (Field f : fb.fields()) {
                    if (f.bt().equals(bt)) {
                        return f;
                    }
                }
            }
        }
        return null;
    }

    private static String valueOf(Field f) {
        return f == null ? "" : f.value();
    }

    // ------------------------------------------------------------ Auswertung

    private List<Block> evaluate(Spec spec) throws XPathExpressionException {
        List<Node> contexts = nodes(spec.context, doc);
        if (contexts.isEmpty()) {
            if (!spec.always) {
                return List.of();
            }
            // Pflichtabschnitt fehlt im XML: gegen ein leeres Dokument auswerten, damit "fehlt" erscheint
            contexts = List.of(doc.getImplementation().createDocument(null, "leer", null).getDocumentElement());
        }
        if (spec.table) {
            return List.of(table(spec, contexts));
        }
        List<Block> out = new ArrayList<>();
        int i = 1;
        for (Node ctx : contexts) {
            List<Field> fields = new ArrayList<>();
            boolean any = false;
            for (F f : spec.fields) {
                Field field = field(f, ctx);
                any |= field.hasValue();
                fields.add(field);
            }
            if (any || spec.always) {
                String title = contexts.size() > 1 ? spec.title + " " + i : spec.title;
                out.add(new FieldBlock(spec.bg, title, visible(fields)));
            }
            i++;
        }
        return out;
    }

    private static List<Field> visible(List<Field> fields) {
        return fields.stream().filter(f -> f.hasValue() || f.missing() || f.shown()).toList();
    }

    private Block table(Spec spec, List<Node> contexts) throws XPathExpressionException {
        List<Column> columns = new ArrayList<>();
        for (F f : spec.fields) {
            columns.add(new Column(f.bt(), f.label(), f.isRight()));
        }
        List<Row> rows = new ArrayList<>();
        // Fehlt ein Pflichtabschnitt im XML, ist der Kontext ein leeres Dokument: Es entsteht eine
        // Zeile, in der alle Pflichtspalten als "fehlt" markiert sind.
        for (Node ctx : contexts) {
            List<String> cells = new ArrayList<>();
            List<Integer> missing = new ArrayList<>();
            int col = 0;
            for (F f : spec.fields) {
                String v = value(f, ctx);
                cells.add(v);
                if (f.isRequired() && v.isEmpty()) {
                    missing.add(col);
                }
                col++;
            }
            List<Field> details = new ArrayList<>();
            for (F f : spec.details) {
                Field d = field(f, ctx);
                if (d.hasValue() || d.missing()) {
                    details.add(d);
                }
            }
            rows.add(new Row(cells, details, missing));
        }
        return new TableBlock(spec.bg, spec.title, columns, rows);
    }

    private Field field(F f, Node ctx) throws XPathExpressionException {
        String v = value(f, ctx);
        return new Field(f.bt(), f.label(), v, f.isRequired() && v.isEmpty(), f.isShown());
    }

    private String value(F f, Node ctx) throws XPathExpressionException {
        List<String> values = new ArrayList<>();
        for (Node n : nodes(f.xpath(), ctx)) {
            String text = n.getTextContent();
            if (text == null) {
                continue;
            }
            text = text.strip().replaceAll("[ \\t]+", " ");
            if (!text.isEmpty()) {
                text = format(f.kind(), text);
                if (!text.isEmpty() && !values.contains(text)) {
                    values.add(text);
                }
            }
        }
        return String.join("\n", values);
    }

    private List<Node> nodes(String expression, Object context) throws XPathExpressionException {
        XPathExpression e = compiled.get(expression);
        if (e == null) {
            e = xpath.compile(expression);
            compiled.put(expression, e);
        }
        NodeList list = (NodeList) e.evaluate(context, XPathConstants.NODESET);
        List<Node> out = new ArrayList<>(list.getLength());
        for (int i = 0; i < list.getLength(); i++) {
            out.add(list.item(i));
        }
        return out;
    }

    // ------------------------------------------------------------ Formatierung

    static String format(Spec.Kind kind, String value) {
        return switch (kind) {
            case DATE -> date(value);
            case INVOICE_TYPE -> withName(value, INVOICE_TYPES);
            case VAT_CATEGORY -> withName(value, VAT_CATEGORIES);
            case PAYMENT_MEANS -> withName(value, PAYMENT_MEANS);
            case NOTE_SUBJECT -> {
                Matcher m = NOTE_PREFIX.matcher(value);
                yield m.matches() ? m.group(1) : "";
            }
            case NOTE_TEXT -> {
                Matcher m = NOTE_PREFIX.matcher(value);
                yield m.matches() ? m.group(2).strip() : value;
            }
            case TEXT -> value;
        };
    }

    /** ISO (2026-09-21) und CII-Format 102 (20260921) werden zu 21.09.2026. */
    static String date(String value) {
        Matcher m = DATE_COMPACT.matcher(value);
        if (!m.matches()) {
            m = DATE_ISO.matcher(value);
        }
        return m.matches() ? m.group(3) + "." + m.group(2) + "." + m.group(1) : value;
    }

    private static String withName(String code, Map<String, String> names) {
        String name = names.get(code);
        return name == null ? code : code + " – " + name;
    }

    // ------------------------------------------------------------------ XPath

    private static XPath newXPath() {
        XPathFactory factory;
        try {
            // Die JDK-eigene Implementierung: Saxon (von Mustang) würde sich sonst vordrängeln
            // und bräuchte eine Anbindung an DOM.
            factory = XPathFactory.newInstance(XPathConstants.DOM_OBJECT_MODEL,
                    "com.sun.org.apache.xpath.internal.jaxp.XPathFactoryImpl", null);
        } catch (Exception | LinkageError e) {
            factory = XPathFactory.newInstance();
        }
        XPath xp = factory.newXPath();
        xp.setNamespaceContext(new NamespaceContext() {
            @Override
            public String getNamespaceURI(String prefix) {
                return PREFIXES.getOrDefault(prefix, XMLConstants.NULL_NS_URI);
            }

            @Override
            public String getPrefix(String uri) {
                return null;
            }

            @Override
            public Iterator<String> getPrefixes(String uri) {
                return List.<String>of().iterator();
            }
        });
        return xp;
    }
}
