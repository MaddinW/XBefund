package de.rechnungslupe.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlLineIndexTest {

    private static final String XML = """
            <?xml version="1.0"?>
            <ubl:Invoice xmlns:ubl="urn:x" xmlns:cbc="urn:y">
              <cbc:ID>1</cbc:ID>
              <ubl:Party>
                <cbc:Name>A</cbc:Name>
              </ubl:Party>
              <ubl:Party>
                <cbc:Name>B</cbc:Name>
              </ubl:Party>
            </ubl:Invoice>
            """;

    @Test
    void findetElementeMitPositionUndIgnoriertPraefixe() {
        XmlLineIndex idx = XmlLineIndex.build(XML);
        assertEquals(2, idx.lineFor("/ubl:Invoice").getAsInt());
        assertEquals(2, idx.lineFor("/Invoice[1]").getAsInt());
        assertEquals(4, idx.lineFor("/Invoice[1]/Party[1]").getAsInt());
        assertEquals(7, idx.lineFor("/Invoice[1]/Party[2]").getAsInt());
        assertEquals(8, idx.lineFor("/Invoice[1]/Party[2]/Name[1]").getAsInt());
    }

    @Test
    void fallbackAufVorfahrenUndAttribute() {
        XmlLineIndex idx = XmlLineIndex.build(XML);
        assertEquals(7, idx.lineFor("/Invoice[1]/Party[2]/Unbekannt[1]").getAsInt());
        assertEquals(3, idx.lineFor("/Invoice[1]/ID[1]/@schemeID").getAsInt());
    }

    @Test
    void kaputtesXmlOderLeereFundstelleLiefertNichts() {
        assertTrue(XmlLineIndex.build("<a><b>").lineFor("/x[1]").isEmpty());
        assertTrue(XmlLineIndex.build(XML).lineFor("").isEmpty());
        assertTrue(XmlLineIndex.build(XML).lineFor(null).isEmpty());
    }
}
