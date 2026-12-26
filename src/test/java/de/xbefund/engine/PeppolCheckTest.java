package de.xbefund.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PeppolCheckTest {

    private static final String PEPPOL = "urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0";
    private static final String XRECHNUNG = "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    @TempDir
    Path dir;

    private boolean check(String xml) throws IOException {
        return PeppolCheck.isPeppolBilling(Files.writeString(dir.resolve("r.xml"), xml));
    }

    private static String ubl(String root, String id) {
        return "<" + root + " xmlns='urn:x' xmlns:cbc='urn:cbc'><cbc:UBLVersionID>2.1</cbc:UBLVersionID><cbc:CustomizationID> "
                + id + " </cbc:CustomizationID></" + root + ">";
    }

    private static String cii(String id) {
        return "<r:CrossIndustryInvoice xmlns:r='urn:r' xmlns:a='urn:a'><r:ExchangedDocumentContext>"
                + "<a:BusinessProcessSpecifiedDocumentContextParameter><a:ID>urn:fdc:peppol.eu:2017:poacc:billing:01:1.0</a:ID>"
                + "</a:BusinessProcessSpecifiedDocumentContextParameter><a:GuidelineSpecifiedDocumentContextParameter><a:ID>"
                + id + "</a:ID></a:GuidelineSpecifiedDocumentContextParameter></r:ExchangedDocumentContext></r:CrossIndustryInvoice>";
    }

    @Test
    void erkenntPeppolInUblUndCii() throws IOException {
        assertTrue(check(ubl("Invoice", PEPPOL)));
        assertTrue(check(ubl("CreditNote", PEPPOL)));
        assertTrue(check(cii(PEPPOL)));
    }

    @Test
    void andereDokumenteSindKeinPeppol() throws IOException {
        assertFalse(check(ubl("Invoice", XRECHNUNG)));
        assertFalse(check(cii(XRECHNUNG)));
        assertFalse(check(ubl("Order", PEPPOL)));
        assertFalse(check("<Invoice/>"));
        assertFalse(check("kein XML"));
    }
}
