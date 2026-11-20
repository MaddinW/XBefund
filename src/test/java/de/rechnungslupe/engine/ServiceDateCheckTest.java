package de.rechnungslupe.engine;

import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceDateCheckTest {

    @TempDir
    Path dir;

    private static String cii(String type, String gross, String note, String delivery, String linePeriod) {
        return "<rsm:CrossIndustryInvoice"
                + " xmlns:rsm=\"urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100\""
                + " xmlns:ram=\"urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100\""
                + " xmlns:udt=\"urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100\">"
                + "<rsm:ExchangedDocument><ram:TypeCode>" + type + "</ram:TypeCode>"
                + "<ram:IssueDateTime><udt:DateTimeString format=\"102\">20260115</udt:DateTimeString></ram:IssueDateTime>"
                + note
                + "</rsm:ExchangedDocument>"
                + "<rsm:SupplyChainTradeTransaction>"
                + linePeriod
                + "<ram:ApplicableHeaderTradeDelivery>" + delivery + "</ram:ApplicableHeaderTradeDelivery>"
                + "<ram:ApplicableHeaderTradeSettlement><ram:SpecifiedTradeSettlementHeaderMonetarySummation>"
                + "<ram:GrandTotalAmount>" + gross + "</ram:GrandTotalAmount>"
                + "</ram:SpecifiedTradeSettlementHeaderMonetarySummation></ram:ApplicableHeaderTradeSettlement>"
                + "</rsm:SupplyChainTradeTransaction></rsm:CrossIndustryInvoice>";
    }

    private static final String DELIVERY_OK =
            "<ram:ActualDeliverySupplyChainEvent><ram:OccurrenceDateTime>"
                    + "<udt:DateTimeString format=\"102\">20260110</udt:DateTimeString>"
                    + "</ram:OccurrenceDateTime></ram:ActualDeliverySupplyChainEvent>";

    private static final String LINE_PERIOD =
            "<ram:IncludedSupplyChainTradeLineItem><ram:SpecifiedLineTradeSettlement><ram:BillingSpecifiedPeriod>"
                    + "<ram:StartDateTime><udt:DateTimeString format=\"102\">20260101</udt:DateTimeString></ram:StartDateTime>"
                    + "</ram:BillingSpecifiedPeriod></ram:SpecifiedLineTradeSettlement></ram:IncludedSupplyChainTradeLineItem>";

    private static String note(String text) {
        return "<ram:IncludedNote><ram:Content>" + text + "</ram:Content></ram:IncludedNote>";
    }

    private List<Finding> run(String xml) throws IOException {
        Path f = dir.resolve("r.xml");
        Files.writeString(f, xml, StandardCharsets.UTF_8);
        return ServiceDateCheck.check(f);
    }

    @Test
    void deliveryDatePresent() throws IOException {
        assertTrue(run(cii("380", "1190.00", "", DELIVERY_OK, "")).isEmpty());
    }

    @Test
    void linePeriodCounts() throws IOException {
        assertTrue(run(cii("380", "1190.00", "", "", LINE_PERIOD)).isEmpty());
    }

    @Test
    void missingAboveLimitIsError() throws IOException {
        List<Finding> f = run(cii("380", "1190.00", "", "", ""));
        assertEquals(1, f.size());
        assertEquals(Severity.ERROR, f.get(0).severity());
        assertEquals(ServiceDateCheck.RULE, f.get(0).ruleId());
    }

    @Test
    void smallAmountIsInfo() throws IOException {
        assertEquals(Severity.INFO, run(cii("380", "250.00", "", "", "")).get(0).severity());
        assertEquals(Severity.ERROR, run(cii("380", "250.01", "", "", "")).get(0).severity());
    }

    @Test
    void prepaymentIsInfo() throws IOException {
        assertEquals(Severity.INFO, run(cii("386", "5000.00", "", "", "")).get(0).severity());
    }

    @Test
    void freeTextHintIsWarning() throws IOException {
        List<Finding> f = run(cii("380", "1190.00", note("Leistungsdatum entspricht dem Rechnungsdatum"), "", ""));
        assertEquals(Severity.WARNING, f.get(0).severity());
    }

    @Test
    void deliveryAfterInvoiceDateIsInfo() throws IOException {
        String late = DELIVERY_OK.replace("20260110", "20260301");
        assertEquals(Severity.INFO, run(cii("380", "1190.00", "", late, "")).get(0).severity());
    }

    @Test
    void ublMissingAndPresent() throws IOException {
        String head = "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\""
                + " xmlns:cac=\"urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2\""
                + " xmlns:cbc=\"urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2\">"
                + "<cbc:IssueDate>2026-01-15</cbc:IssueDate><cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>";
        String total = "<cac:LegalMonetaryTotal><cbc:TaxInclusiveAmount currencyID=\"EUR\">1190.00</cbc:TaxInclusiveAmount>"
                + "</cac:LegalMonetaryTotal>";
        assertEquals(Severity.ERROR, run(head + total + "</Invoice>").get(0).severity());
        assertTrue(run(head + "<cac:Delivery><cbc:ActualDeliveryDate>2026-01-10</cbc:ActualDeliveryDate></cac:Delivery>"
                + total + "</Invoice>").isEmpty());
        assertTrue(run(head + total + "<cac:InvoiceLine><cac:InvoicePeriod><cbc:StartDate>2026-01-01</cbc:StartDate>"
                + "</cac:InvoicePeriod></cac:InvoiceLine></Invoice>").isEmpty());
    }
}
