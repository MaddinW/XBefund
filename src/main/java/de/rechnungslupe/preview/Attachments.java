package de.rechnungslupe.preview;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/** Holt die in die Rechnung eingebetteten Anhänge (BT-125) aus UBL und CII. */
public final class Attachments {

    private static final String NS_UBL_CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String NS_UBL_CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String NS_CII_RAM = "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100";

    /**
     * Ein eingebetteter Anhang. {@code data} ist leer, wenn der Base64-Inhalt nicht lesbar war;
     * {@code error} sagt dann warum.
     */
    public record Attachment(String id, String description, String filename, String mimeType, byte[] data, String error) {

        /** PDF nur, wenn der Inhalt tatsächlich mit %PDF- beginnt; der deklarierte Typ allein genügt nicht. */
        public boolean isPdf() {
            return error == null && startsWith("%PDF-");
        }

        /** Bild nur, wenn die Kopfbytes zu PNG, JPEG oder GIF passen; der deklarierte Typ allein genügt nicht. */
        public boolean isImage() {
            return error == null && imageExtension() != null;
        }

        /** Dateiendung passend zum erkannten Inhalt ("pdf", "png", "jpg", "gif"), sonst null. */
        public String detectedExtension() {
            if (isPdf()) {
                return "pdf";
            }
            return error == null ? imageExtension() : null;
        }

        private String imageExtension() {
            if (startsWith(new int[]{0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
                return "png";
            }
            if (startsWith(new int[]{0xFF, 0xD8, 0xFF})) {
                return "jpg";
            }
            if (startsWith("GIF87a") || startsWith("GIF89a")) {
                return "gif";
            }
            return null;
        }

        /** Dateiname ohne Pfadanteile; der Name stammt aus der Rechnung und ist nicht vertrauenswürdig. */
        public String safeFilename() {
            String name = filename.isBlank() ? id : filename;
            name = name.replace((char) 92, '/');
            name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}<>:\"|?*]", "_").strip();
            name = name.replaceAll("[. ]+$", "");
            if (name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?")) {
                name = "_" + name;
            }
            if (name.length() > 120) {
                name = name.substring(0, 120).replaceAll("[. ]+$", "");
            }
            if (name.isEmpty() || name.equals(".") || name.equals("..")) {
                name = "Anhang";
            }
            return name;
        }

        /** Name für das Öffnen durch das Betriebssystem: die Endung folgt immer dem erkannten Inhalt. */
        public String openFilename() {
            String name = safeFilename();
            int dot = name.lastIndexOf('.');
            String base = dot > 0 ? name.substring(0, dot) : name;
            String ext = detectedExtension();
            return ext == null ? name : base + "." + ext;
        }

        /** Beschriftung für die Auswahl: Dateiname, sonst Kennung. */
        public String label() {
            String name = filename.isBlank() ? id : filename;
            return name.isBlank() ? "Anhang" : name;
        }

        private boolean startsWith(String magic) {
            int[] codes = magic.chars().toArray();
            return startsWith(codes);
        }

        private boolean startsWith(int[] magic) {
            if (data.length < magic.length) {
                return false;
            }
            for (int i = 0; i < magic.length; i++) {
                if ((data[i] & 0xff) != magic[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    private Attachments() {
    }

    /** Liefert die eingebetteten Anhänge; bei nicht lesbarem XML eine leere Liste (das meldet schon die Prüfung). */
    public static List<Attachment> parse(byte[] xml) {
        Document doc;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            return List.of();
        }
        List<Attachment> out = new ArrayList<>();
        NodeList ubl = doc.getElementsByTagNameNS(NS_UBL_CBC, "EmbeddedDocumentBinaryObject");
        for (int i = 0; i < ubl.getLength(); i++) {
            Element object = (Element) ubl.item(i);
            Element reference = ancestor(object, NS_UBL_CAC, "AdditionalDocumentReference");
            out.add(attachment(object,
                    child(reference, NS_UBL_CBC, "ID"),
                    child(reference, NS_UBL_CBC, "DocumentDescription")));
        }
        NodeList cii = doc.getElementsByTagNameNS(NS_CII_RAM, "AttachmentBinaryObject");
        for (int i = 0; i < cii.getLength(); i++) {
            Element object = (Element) cii.item(i);
            Element reference = ancestor(object, NS_CII_RAM, "AdditionalReferencedDocument");
            out.add(attachment(object,
                    child(reference, NS_CII_RAM, "IssuerAssignedID"),
                    child(reference, NS_CII_RAM, "Name")));
        }
        return List.copyOf(out);
    }

    private static Attachment attachment(Element object, String id, String description) {
        String filename = object.getAttribute("filename").strip();
        String mime = object.getAttribute("mimeCode").strip();
        byte[] data = new byte[0];
        String error = null;
        try {
            // Zeilenumbrüche sind üblich; sonst strikt, der MIME-Decoder würde ungültige Zeichen stillschweigend überspringen
            data = Base64.getDecoder().decode(object.getTextContent().replaceAll("\\s+", ""));
            if (data.length == 0) {
                error = "Der Anhang ist leer.";
            }
        } catch (IllegalArgumentException e) {
            error = "Der Inhalt des Anhangs ist kein gültiges Base64.";
        }
        return new Attachment(id, description, filename, mime, data, error);
    }

    private static Element ancestor(Node node, String ns, String local) {
        for (Node n = node.getParentNode(); n != null; n = n.getParentNode()) {
            if (n instanceof Element e && ns.equals(e.getNamespaceURI()) && local.equals(e.getLocalName())) {
                return e;
            }
        }
        return null;
    }

    private static String child(Element parent, String ns, String local) {
        if (parent == null) {
            return "";
        }
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && ns.equals(e.getNamespaceURI()) && local.equals(e.getLocalName())) {
                return e.getTextContent().strip();
            }
        }
        return "";
    }
}
