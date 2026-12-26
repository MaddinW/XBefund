package de.xbefund.engine;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Erkennt Rechnungen nach Peppol BIS Billing 3 an der Spezifikationskennung (BT-24). */
public final class PeppolCheck {

    public static final String RULE = "PEPPOL-NICHT-GEPRUEFT";
    public static final String MESSAGE = "Peppol-BIS-Billing-Rechnung: Die KoSIT-Prüfkonfiguration für XRechnung enthält dafür kein "
            + "Prüfszenario. Die Peppol-Regeln wurden nicht vollständig geprüft; das Gesamtergebnis beruht auf Mustang.";

    private static final String PREFIX = "urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0";

    private PeppolCheck() {
    }

    /** BT-24: UBL /Invoice|CreditNote/CustomizationID, CII …/GuidelineSpecifiedDocumentContextParameter/ID. */
    static boolean isPeppolBilling(Path xml) {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try (InputStream in = Files.newInputStream(xml)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in);
            try {
                int depth = 0;
                String root = "";
                String parent = "";
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.END_ELEMENT) {
                        depth--;
                    } else if (event == XMLStreamConstants.START_ELEMENT) {
                        depth++;
                        String name = reader.getLocalName();
                        if (depth == 1) {
                            root = name;
                        }
                        boolean ubl = depth == 2 && name.equals("CustomizationID")
                                && (root.equals("Invoice") || root.equals("CreditNote"));
                        boolean cii = depth == 4 && name.equals("ID") && root.equals("CrossIndustryInvoice")
                                && parent.equals("GuidelineSpecifiedDocumentContextParameter");
                        if (ubl || cii) {
                            return reader.getElementText().trim().startsWith(PREFIX);
                        }
                        parent = name;
                    }
                }
                return false;
            } finally {
                reader.close();
            }
        } catch (IOException | XMLStreamException e) {
            return false;
        }
    }
}
