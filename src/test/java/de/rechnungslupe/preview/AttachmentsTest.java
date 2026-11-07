package de.rechnungslupe.preview;

import de.rechnungslupe.preview.Attachments.Attachment;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttachmentsTest {

    private static byte[] pdf() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] xml(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Base64 mit Zeilenumbrüchen, wie es Rechnungssoftware schreibt. */
    private static String wrapped(byte[] data) {
        return Base64.getMimeEncoder(76, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(data);
    }

    @Test
    void ublEmbeddedPdf() throws IOException {
        byte[] pdf = pdf();
        List<Attachment> list = Attachments.parse(xml("""
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                         xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                         xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
                  <cac:AdditionalDocumentReference>
                    <cbc:ID>ANL-1</cbc:ID>
                    <cbc:DocumentDescription>Leistungsnachweis</cbc:DocumentDescription>
                    <cac:Attachment>
                      <cbc:EmbeddedDocumentBinaryObject mimeCode="application/pdf" filename="nachweis.pdf">%s</cbc:EmbeddedDocumentBinaryObject>
                    </cac:Attachment>
                  </cac:AdditionalDocumentReference>
                  <cac:AdditionalDocumentReference>
                    <cbc:ID>nur-Link</cbc:ID>
                    <cac:Attachment><cac:ExternalReference><cbc:URI>https://example.org/x</cbc:URI></cac:ExternalReference></cac:Attachment>
                  </cac:AdditionalDocumentReference>
                </Invoice>
                """.formatted(wrapped(pdf))));
        assertEquals(1, list.size());
        Attachment a = list.get(0);
        assertEquals("ANL-1", a.id());
        assertEquals("Leistungsnachweis", a.description());
        assertEquals("nachweis.pdf", a.filename());
        assertNull(a.error());
        assertTrue(a.isPdf());
        assertEquals(pdf.length, a.data().length);
    }

    @Test
    void ciiEmbeddedPdf() throws IOException {
        List<Attachment> list = Attachments.parse(xml("""
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                    xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100">
                  <ram:AdditionalReferencedDocument>
                    <ram:IssuerAssignedID>ANL-2</ram:IssuerAssignedID>
                    <ram:Name>Aufstellung</ram:Name>
                    <ram:AttachmentBinaryObject mimeCode="application/pdf" filename="aufstellung.pdf">%s</ram:AttachmentBinaryObject>
                  </ram:AdditionalReferencedDocument>
                </rsm:CrossIndustryInvoice>
                """.formatted(wrapped(pdf()))));
        assertEquals(1, list.size());
        assertEquals("ANL-2", list.get(0).id());
        assertEquals("Aufstellung", list.get(0).description());
        assertTrue(list.get(0).isPdf());
    }

    @Test
    void wrongMimeCodeButPdfContentIsStillPdf() throws IOException {
        List<Attachment> list = Attachments.parse(xml("""
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                    xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100">
                  <ram:AdditionalReferencedDocument>
                    <ram:AttachmentBinaryObject mimeCode="application/octet-stream" filename="x.bin">%s</ram:AttachmentBinaryObject>
                  </ram:AdditionalReferencedDocument>
                </rsm:CrossIndustryInvoice>
                """.formatted(wrapped(pdf()))));
        assertTrue(list.get(0).isPdf());
    }

    @Test
    void invalidBase64IsReportedNotThrown() {
        List<Attachment> list = Attachments.parse(xml("""
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                         xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                         xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
                  <cac:AdditionalDocumentReference><cbc:ID>1</cbc:ID><cac:Attachment>
                    <cbc:EmbeddedDocumentBinaryObject mimeCode="application/pdf" filename="a.pdf">!!kein base64!!</cbc:EmbeddedDocumentBinaryObject>
                  </cac:Attachment></cac:AdditionalDocumentReference>
                </Invoice>
                """));
        assertEquals(1, list.size());
        assertNotNull(list.get(0).error());
        assertFalse(list.get(0).isPdf());
    }

    @Test
    void noAttachmentsAndBrokenXml() {
        assertTrue(Attachments.parse(xml("<a/>")).isEmpty());
        assertTrue(Attachments.parse(xml("<a>")).isEmpty());
    }

    @Test
    void filenameFromInvoiceCannotEscapeDirectory() {
        Attachment a = new Attachment("1", "", "..\\..\\Windows\\evil<>.pdf", "application/pdf", new byte[]{1}, null);
        assertEquals("evil__.pdf", a.safeFilename());
        assertEquals("Anhang", new Attachment("", "", "..", "", new byte[]{1}, null).safeFilename());
    }

    @Test
    void declaredImageTypeWithForeignContentIsNeitherImageNorOpenable() {
        byte[] exe = {'M', 'Z', (byte) 0x90, 0, 3};
        Attachment a = new Attachment("1", "", "payload.exe", "image/png", exe, null);
        assertFalse(a.isImage());
        assertFalse(a.isPdf());
        assertNull(a.detectedExtension());
    }

    @Test
    void openFilenameFollowsDetectedContent() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0};
        Attachment image = new Attachment("1", "", "scan.exe", "image/png", png, null);
        assertTrue(image.isImage());
        assertEquals("scan.png", image.openFilename());
        Attachment pdf = new Attachment("2", "", "x.bat", "application/pdf", "%PDF-1.4".getBytes(), null);
        assertEquals("x.pdf", pdf.openFilename());
    }

    @Test
    void reservedWindowsNamesAndTrailingDotsAreDefused() {
        assertEquals("_CON", new Attachment("1", "", "CON", "", new byte[]{1}, null).safeFilename());
        assertEquals("_nul.txt", new Attachment("1", "", "nul.txt", "", new byte[]{1}, null).safeFilename());
        assertEquals("datei", new Attachment("1", "", "datei. .", "", new byte[]{1}, null).safeFilename());
    }
}
