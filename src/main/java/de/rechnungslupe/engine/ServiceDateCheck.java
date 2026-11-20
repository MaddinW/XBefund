package de.rechnungslupe.engine;

import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.Source;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Prüft, ob die Rechnung ein Leistungsdatum bzw. einen Leistungszeitraum enthält
 * (§ 14 Abs. 4 Nr. 6 UStG). EN 16931 und XRechnung schreiben die Angabe nicht vor,
 * der KoSIT-Validator meldet das Fehlen deshalb nicht.
 *
 * <p>Als Angabe gelten: Lieferdatum (BT-72), Rechnungszeitraum (BT-73/74) und
 * Leistungszeiträume der Positionen (BT-134/135).
 *
 * <p>Ausnahmen: Kleinbetragsrechnung bis 250 EUR brutto (§ 33 UStDV) und
 * Vorausrechnung/Anzahlung (Typ 386, § 14 Abs. 5 UStG). Ein Freitext-Hinweis
 * "Leistungsdatum entspricht Rechnungsdatum" (UStAE 14.5 Abs. 16) ist zulässig,
 * wird aber nur als Warnung gemeldet, weil er nicht maschinenlesbar ist.
 *
 * <p>Der Fehlerfall (kein XML lesbar) liefert keine Befunde; das meldet bereits KoSIT.
 */
public final class ServiceDateCheck {

    static final String RULE = "UStG-14-4-6";
    static final String AREA = "ustg";
    static final BigDecimal SMALL_AMOUNT_LIMIT = new BigDecimal("250");
    private static final String TYPE_PREPAYMENT = "386";

    private static final Pattern SAME_AS_INVOICE_DATE = Pattern.compile(
            "(leistung|lieferung|liefer)\\w*[^.]{0,40}(entspricht|gleich|identisch|=)[^.]{0,20}rechnungsdatum",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Map<String, String> NS = Map.of(
            "rsm", "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100",
            "ram", "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100",
            "udt", "urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100",
            "cac", "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2",
            "cbc", "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2");

    /** Die Fundstellen unterscheiden sich nur zwischen CII und UBL. */
    private record Paths(
            String invoiceDate, String typeCode, String gross, String notes,
            String deliveryDate, String headerPeriod, String linePeriods) {
    }

    private static final String CII_TRADE = "/rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction";
    private static final Paths CII = new Paths(
            "/rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:IssueDateTime/udt:DateTimeString",
            "/rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:TypeCode",
            CII_TRADE + "/ram:ApplicableHeaderTradeSettlement/ram:SpecifiedTradeSettlementHeaderMonetarySummation/ram:GrandTotalAmount",
            "/rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:IncludedNote/ram:Content",
            CII_TRADE + "/ram:ApplicableHeaderTradeDelivery/ram:ActualDeliverySupplyChainEvent/ram:OccurrenceDateTime/udt:DateTimeString",
            CII_TRADE + "/ram:ApplicableHeaderTradeSettlement/ram:BillingSpecifiedPeriod/*/udt:DateTimeString",
            CII_TRADE + "/ram:IncludedSupplyChainTradeLineItem/ram:SpecifiedLineTradeSettlement/ram:BillingSpecifiedPeriod/*/udt:DateTimeString");

    private static final Paths UBL = new Paths(
            "/*/cbc:IssueDate",
            "/*/*[self::cbc:InvoiceTypeCode or self::cbc:CreditNoteTypeCode]",
            "/*/cac:LegalMonetaryTotal/cbc:TaxInclusiveAmount",
            "/*/cbc:Note",
            "/*/cac:Delivery/cbc:ActualDeliveryDate",
            "/*/cac:InvoicePeriod/*[self::cbc:StartDate or self::cbc:EndDate]",
            "/*/*[self::cac:InvoiceLine or self::cac:CreditNoteLine]/cac:InvoicePeriod/*[self::cbc:StartDate or self::cbc:EndDate]");

    private ServiceDateCheck() {
    }

    public static List<Finding> check(Path xmlFile) {
        Document doc = parse(xmlFile);
        if (doc == null || doc.getDocumentElement() == null) {
            return List.of();
        }
        String root = doc.getDocumentElement().getLocalName();
        Paths p;
        if ("CrossIndustryInvoice".equals(root)) {
            p = CII;
        } else if ("Invoice".equals(root) || "CreditNote".equals(root)) {
            p = UBL;
        } else {
            return List.of();
        }
        try {
            return evaluate(doc, p);
        } catch (javax.xml.xpath.XPathExpressionException e) {
            return List.of();
        }
    }

    private static List<Finding> evaluate(Document doc, Paths p) throws javax.xml.xpath.XPathExpressionException {
        XPath xp = XPathFactory.newInstance().newXPath();
        xp.setNamespaceContext(new NamespaceContext() {
            @Override
            public String getNamespaceURI(String prefix) {
                return NS.getOrDefault(prefix, XMLConstants.NULL_NS_URI);
            }

            @Override
            public String getPrefix(String uri) {
                return null;
            }

            @Override
            public Iterator<String> getPrefixes(String uri) {
                return null;
            }
        });

        LocalDate invoiceDate = parseDate(string(xp, doc, p.invoiceDate()));
        LocalDate delivery = parseDate(string(xp, doc, p.deliveryDate()));
        List<LocalDate> headerPeriod = dates(xp, doc, p.headerPeriod());
        List<LocalDate> linePeriods = dates(xp, doc, p.linePeriods());

        List<Finding> out = new ArrayList<>();
        boolean present = delivery != null || !headerPeriod.isEmpty() || !linePeriods.isEmpty();

        if (!present) {
            out.add(missing(xp, doc, p));
        } else if (invoiceDate != null) {
            LocalDate latest = delivery;
            for (LocalDate d : headerPeriod) {
                if (latest == null || d.isAfter(latest)) {
                    latest = d;
                }
            }
            if (latest != null && latest.isAfter(invoiceDate)) {
                out.add(finding(Severity.INFO,
                        "Das Leistungsdatum (" + latest + ") liegt nach dem Rechnungsdatum (" + invoiceDate
                                + "). Das ist z. B. bei Vorausrechnungen zulässig, sonst bitte prüfen.",
                        p.deliveryDate()));
            }
        }
        return out;
    }

    private static Finding missing(XPath xp, Document doc, Paths p) throws javax.xml.xpath.XPathExpressionException {
        String type = string(xp, doc, p.typeCode());
        if (TYPE_PREPAYMENT.equals(type)) {
            return finding(Severity.INFO,
                    "Kein Leistungsdatum angegeben. Bei Vorausrechnungen/Anzahlungen genügt der Zeitpunkt der "
                            + "Vereinnahmung des Entgelts (§ 14 Abs. 4 Nr. 6, Abs. 5 UStG).",
                    p.deliveryDate());
        }
        BigDecimal gross = parseAmount(string(xp, doc, p.gross()));
        if (gross != null && gross.abs().compareTo(SMALL_AMOUNT_LIMIT) <= 0) {
            return finding(Severity.INFO,
                    "Kein Leistungsdatum angegeben. Bei Kleinbetragsrechnungen bis 250 EUR brutto ist das "
                            + "zulässig (§ 33 UStDV).",
                    p.deliveryDate());
        }
        if (SAME_AS_INVOICE_DATE.matcher(strings(xp, doc, p.notes())).find()) {
            return finding(Severity.WARNING,
                    "Das Leistungsdatum ist nur als Freitext-Hinweis „entspricht dem Rechnungsdatum“ angegeben. "
                            + "Das ist zulässig, aber nicht maschinenlesbar; besser BT-72 oder BT-73/74 füllen.",
                    p.notes());
        }
        return finding(Severity.ERROR,
                "Es fehlt das Liefer-/Leistungsdatum (BT-72) bzw. der Leistungszeitraum (BT-73/74, BT-134/135). "
                        + "Pflichtangabe nach § 14 Abs. 4 Nr. 6 UStG; EN 16931 und XRechnung verlangen sie nicht.",
                p.deliveryDate());
    }

    private static Finding finding(Severity severity, String message, String location) {
        return new Finding(Source.RECHNUNGSLUPE, severity, RULE, message, location, AREA);
    }

    // --- Hilfsfunktionen ---

    private static String string(XPath xp, Document doc, String expr) throws javax.xml.xpath.XPathExpressionException {
        return xp.evaluate(expr, doc).trim();
    }

    private static String strings(XPath xp, Document doc, String expr) throws javax.xml.xpath.XPathExpressionException {
        NodeList nodes = (NodeList) xp.evaluate(expr, doc, XPathConstants.NODESET);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nodes.getLength(); i++) {
            sb.append(nodes.item(i).getTextContent()).append('\n');
        }
        return sb.toString();
    }

    private static List<LocalDate> dates(XPath xp, Document doc, String expr) throws javax.xml.xpath.XPathExpressionException {
        NodeList nodes = (NodeList) xp.evaluate(expr, doc, XPathConstants.NODESET);
        List<LocalDate> out = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node n = nodes.item(i);
            LocalDate d = parseDate(n.getTextContent());
            if (d != null) {
                out.add(d);
            }
        }
        return out;
    }

    /** Liest yyyyMMdd (CII Format 102) und yyyy-MM-dd (UBL); sonst null. */
    static LocalDate parseDate(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        try {
            if (s.matches("\\d{8}")) {
                return LocalDate.parse(s, DateTimeFormatter.BASIC_ISO_DATE);
            }
            if (s.length() >= 10 && s.substring(0, 10).matches("\\d{4}-\\d{2}-\\d{2}")) {
                return LocalDate.parse(s.substring(0, 10));
            }
        } catch (java.time.DateTimeException e) {
            return null;
        }
        return null;
    }

    private static BigDecimal parseAmount(String raw) {
        try {
            return raw.isBlank() ? null : new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Document parse(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            return f.newDocumentBuilder().parse(in);
        } catch (IOException | javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException e) {
            return null;
        }
    }
}
