package de.rechnungslupe.preview;

import de.rechnungslupe.preview.Spec.Kind;

import java.util.ArrayList;
import java.util.List;

import static de.rechnungslupe.preview.Spec.F.f;
import static de.rechnungslupe.preview.Spec.fields;
import static de.rechnungslupe.preview.Spec.table;

/** Zuordnung der EN-16931-Geschäftsbegriffe zu UN/CEFACT CII D16B (ZUGFeRD, Factur-X, XRechnung-CII). */
final class CiiMapping {

    private static final String ROOT = "/rsm:CrossIndustryInvoice";
    private static final String TX = "rsm:SupplyChainTradeTransaction/";
    private static final String A = TX + "ram:ApplicableHeaderTradeAgreement/";
    private static final String D = TX + "ram:ApplicableHeaderTradeDelivery/";
    private static final String S = TX + "ram:ApplicableHeaderTradeSettlement/";
    private static final String ABS_A = ROOT + "/" + A;
    private static final String ABS_D = ROOT + "/" + D;
    private static final String ABS_S = ROOT + "/" + S;
    private static final String DATE = "/udt:DateTimeString";
    private static final String VAT_ID = "ram:SpecifiedTaxRegistration/ram:ID[@schemeID='VA']";
    private static final String LINE_ITEM = ROOT + "/" + TX + "ram:IncludedSupplyChainTradeLineItem";
    private static final String LS = "ram:SpecifiedLineTradeSettlement/";
    private static final String LA = "ram:SpecifiedLineTradeAgreement/";
    private static final String PRODUCT = "ram:SpecifiedTradeProduct/";

    private CiiMapping() {
    }

    /**
     * Anschrift (BG-5/8/12/15). Die BT-Nummern kommen in der Reihenfolge Straße, Adresszeile 2,
     * Adresszeile 3, Postleitzahl, Ort, Region, Land.
     */
    private static Spec addressSpec(String bg, String title, String context, String[] bts, boolean required) {
        Spec.F country = f(bts[6], "Land", "ram:CountryID");
        Spec spec = fields(bg, title, context,
                f(bts[0], "Straße", "ram:LineOne"),
                f(bts[1], "Adresszeile 2", "ram:LineTwo"),
                f(bts[2], "Adresszeile 3", "ram:LineThree"),
                f(bts[3], "Postleitzahl", "ram:PostcodeCode"),
                f(bts[4], "Ort", "ram:CityName"),
                f(bts[5], "Region", "ram:CountrySubDivisionName"),
                required ? country.required() : country);
        return required ? spec.always() : spec;
    }

    static List<Spec> specs() {
        List<Spec> s = new ArrayList<>();

        s.add(fields("BG-2", "Rechnungskopf", ROOT,
                f("BT-24", "Spezifikationskennung", "rsm:ExchangedDocumentContext/ram:GuidelineSpecifiedDocumentContextParameter/ram:ID").show(),
                f("BT-23", "Geschäftsprozess", "rsm:ExchangedDocumentContext/ram:BusinessProcessSpecifiedDocumentContextParameter/ram:ID"),
                f("BT-1", "Rechnungsnummer", "rsm:ExchangedDocument/ram:ID").required(),
                f("BT-2", "Rechnungsdatum", "rsm:ExchangedDocument/ram:IssueDateTime" + DATE).required().date(),
                f("BT-3", "Rechnungstyp", "rsm:ExchangedDocument/ram:TypeCode").required().kind(Kind.INVOICE_TYPE),
                f("BT-5", "Rechnungswährung", S + "ram:InvoiceCurrencyCode").required(),
                f("BT-6", "Steuerwährung", S + "ram:TaxCurrencyCode"),
                f("BT-7", "Steuerdatum", S + "ram:ApplicableTradeTax/ram:TaxPointDate/udt:DateString").date(),
                f("BT-8", "Datumscode für die Steuer", S + "ram:ApplicableTradeTax/ram:DueDateTypeCode"),
                f("BT-9", "Fälligkeitsdatum", S + "ram:SpecifiedTradePaymentTerms/ram:DueDateDateTime" + DATE).date(),
                f("BT-10", "Käuferreferenz / Leitweg-ID", A + "ram:BuyerReference").show(),
                f("BT-19", "Buchungskonto des Käufers", S + "ram:ReceivableSpecifiedTradeAccountingAccount/ram:ID"),
                f("BT-20", "Zahlungsbedingungen", S + "ram:SpecifiedTradePaymentTerms/ram:Description")));

        s.add(fields("BG-1", "Anmerkungen", ROOT,
                f("BT-21", "Betreff-Code", "rsm:ExchangedDocument/ram:IncludedNote/ram:SubjectCode"),
                f("BT-22", "Anmerkung", "rsm:ExchangedDocument/ram:IncludedNote/ram:Content")));

        s.add(fields("BG-14", "Rechnungszeitraum", ABS_S + "ram:BillingSpecifiedPeriod",
                f("BT-73", "Beginn", "ram:StartDateTime" + DATE).date(),
                f("BT-74", "Ende", "ram:EndDateTime" + DATE).date()));

        s.add(fields("", "Referenzen", ROOT,
                f("BT-11", "Projektnummer", A + "ram:SpecifiedProcuringProject/ram:ID"),
                f("BT-12", "Vertragsnummer", A + "ram:ContractReferencedDocument/ram:IssuerAssignedID"),
                f("BT-13", "Bestellnummer", A + "ram:BuyerOrderReferencedDocument/ram:IssuerAssignedID"),
                f("BT-14", "Auftragsnummer", A + "ram:SellerOrderReferencedDocument/ram:IssuerAssignedID"),
                f("BT-15", "Wareneingangsmeldung", D + "ram:ReceivingAdviceReferencedDocument/ram:IssuerAssignedID"),
                f("BT-16", "Lieferavis", D + "ram:DespatchAdviceReferencedDocument/ram:IssuerAssignedID"),
                f("BT-17", "Ausschreibung / Los", A + "ram:AdditionalReferencedDocument[ram:TypeCode='50']/ram:IssuerAssignedID"),
                f("BT-18", "Objektkennung", A + "ram:AdditionalReferencedDocument[ram:TypeCode='130']/ram:IssuerAssignedID")));

        s.add(fields("BG-3", "Vorangegangene Rechnung", ABS_S + "ram:InvoiceReferencedDocument",
                f("BT-25", "Rechnungsnummer", "ram:IssuerAssignedID").show(),
                f("BT-26", "Rechnungsdatum", "ram:FormattedIssueDateTime/qdt:DateTimeString").date()));

        // ---- Verkäufer
        String seller = ABS_A + "ram:SellerTradeParty";
        s.add(fields("BG-4", "Verkäufer", seller,
                f("BT-27", "Name", "ram:Name").required(),
                f("BT-28", "Handelsname", "ram:SpecifiedLegalOrganization/ram:TradingBusinessName"),
                f("BT-29", "Kennung", "ram:ID | ram:GlobalID").show(),
                f("BT-30", "Handelsregister-/Registernummer", "ram:SpecifiedLegalOrganization/ram:ID").show(),
                f("BT-31", "USt-IdNr.", VAT_ID).show(),
                f("BT-32", "Steuernummer", "ram:SpecifiedTaxRegistration/ram:ID[@schemeID='FC']").show(),
                f("BT-33", "Rechtliche Informationen", "ram:Description"),
                f("BT-34", "Elektronische Adresse", "ram:URIUniversalCommunication/ram:URIID").show()).always());
        s.add(addressSpec("BG-5", "Verkäufer – Anschrift", seller + "/ram:PostalTradeAddress",
                new String[]{"BT-35", "BT-36", "BT-162", "BT-38", "BT-37", "BT-39", "BT-40"}, true));
        s.add(fields("BG-6", "Verkäufer – Kontakt", seller + "/ram:DefinedTradeContact",
                f("BT-41", "Name", "ram:PersonName | ram:DepartmentName"),
                f("BT-42", "Telefon", "ram:TelephoneUniversalCommunication/ram:CompleteNumber"),
                f("BT-43", "E-Mail", "ram:EmailURIUniversalCommunication/ram:URIID")));

        // ---- Käufer
        String buyer = ABS_A + "ram:BuyerTradeParty";
        s.add(fields("BG-7", "Käufer", buyer,
                f("BT-44", "Name", "ram:Name").required(),
                f("BT-45", "Handelsname", "ram:SpecifiedLegalOrganization/ram:TradingBusinessName"),
                f("BT-46", "Kennung", "ram:ID | ram:GlobalID"),
                f("BT-47", "Handelsregister-/Registernummer", "ram:SpecifiedLegalOrganization/ram:ID"),
                f("BT-48", "USt-IdNr.", VAT_ID),
                f("BT-49", "Elektronische Adresse", "ram:URIUniversalCommunication/ram:URIID").show()).always());
        s.add(addressSpec("BG-8", "Käufer – Anschrift", buyer + "/ram:PostalTradeAddress",
                new String[]{"BT-50", "BT-51", "BT-163", "BT-53", "BT-52", "BT-54", "BT-55"}, true));
        s.add(fields("BG-9", "Käufer – Kontakt", buyer + "/ram:DefinedTradeContact",
                f("BT-56", "Name", "ram:PersonName | ram:DepartmentName"),
                f("BT-57", "Telefon", "ram:TelephoneUniversalCommunication/ram:CompleteNumber"),
                f("BT-58", "E-Mail", "ram:EmailURIUniversalCommunication/ram:URIID")));

        // ---- Weitere Beteiligte
        s.add(fields("BG-10", "Zahlungsempfänger", ABS_S + "ram:PayeeTradeParty",
                f("BT-59", "Name", "ram:Name"),
                f("BT-60", "Kennung", "ram:ID | ram:GlobalID"),
                f("BT-61", "Registernummer", "ram:SpecifiedLegalOrganization/ram:ID")));
        String rep = ABS_A + "ram:SellerTaxRepresentativeTradeParty";
        s.add(fields("BG-11", "Steuervertreter des Verkäufers", rep,
                f("BT-62", "Name", "ram:Name"),
                f("BT-63", "USt-IdNr.", VAT_ID)));
        s.add(addressSpec("BG-12", "Steuervertreter – Anschrift", rep + "/ram:PostalTradeAddress",
                new String[]{"BT-64", "BT-65", "BT-164", "BT-67", "BT-66", "BT-68", "BT-69"}, false));

        // ---- Lieferung
        s.add(fields("BG-13", "Lieferung", ROOT,
                f("BT-70", "Name des Empfängers", D + "ram:ShipToTradeParty/ram:Name"),
                f("BT-71", "Lieferort (Kennung)", D + "ram:ShipToTradeParty/ram:ID"),
                f("BT-72", "Lieferdatum", D + "ram:ActualDeliverySupplyChainEvent/ram:OccurrenceDateTime" + DATE).date()));
        s.add(addressSpec("BG-15", "Lieferanschrift", ABS_D + "ram:ShipToTradeParty/ram:PostalTradeAddress",
                new String[]{"BT-75", "BT-76", "BT-165", "BT-78", "BT-77", "BT-79", "BT-80"}, false));

        // ---- Zahlung
        s.add(fields("BG-16", "Zahlungsanweisung", ABS_S + "ram:SpecifiedTradeSettlementPaymentMeans",
                f("BT-81", "Zahlungsart", "ram:TypeCode").kind(Kind.PAYMENT_MEANS).show(),
                f("BT-82", "Zahlungsart (Text)", "ram:Information"),
                f("BT-83", "Verwendungszweck", "../ram:PaymentReference"),
                f("BT-84", "IBAN / Kontonummer", "ram:PayeePartyCreditorFinancialAccount/ram:IBANID | ram:PayeePartyCreditorFinancialAccount/ram:ProprietaryID"),
                f("BT-85", "Kontoinhaber", "ram:PayeePartyCreditorFinancialAccount/ram:AccountName"),
                f("BT-86", "BIC", "ram:PayeeSpecifiedCreditorFinancialInstitution/ram:BICID"),
                f("BT-87", "Kartennummer (Ende)", "ram:ApplicableTradeSettlementFinancialCard/ram:ID"),
                f("BT-88", "Karteninhaber", "ram:ApplicableTradeSettlementFinancialCard/ram:CardholderName"),
                f("BT-89", "Mandatsreferenz", "../ram:SpecifiedTradePaymentTerms/ram:DirectDebitMandateID"),
                f("BT-90", "Gläubiger-Identifikationsnummer", "../ram:CreditorReferenceID"),
                f("BT-91", "Belastetes Konto (IBAN)", "ram:PayerPartyDebtorFinancialAccount/ram:IBANID")));

        // ---- Nachlässe und Abgaben auf Dokumentebene
        s.add(table("BG-20", "Nachlässe auf Dokumentebene", ABS_S + "ram:SpecifiedTradeAllowanceCharge[ram:ChargeIndicator/udt:Indicator='false']",
                f("BT-97", "Grund", "ram:Reason"),
                f("BT-98", "Code", "ram:ReasonCode"),
                f("BT-93", "Basisbetrag", "ram:BasisAmount").right(),
                f("BT-94", "Prozentsatz", "ram:CalculationPercent").right(),
                f("BT-96", "USt-Satz %", "ram:CategoryTradeTax/ram:RateApplicablePercent").right(),
                f("BT-92", "Betrag", "ram:ActualAmount").right()));
        s.add(table("BG-21", "Abgaben auf Dokumentebene", ABS_S + "ram:SpecifiedTradeAllowanceCharge[ram:ChargeIndicator/udt:Indicator='true']",
                f("BT-104", "Grund", "ram:Reason"),
                f("BT-105", "Code", "ram:ReasonCode"),
                f("BT-100", "Basisbetrag", "ram:BasisAmount").right(),
                f("BT-101", "Prozentsatz", "ram:CalculationPercent").right(),
                f("BT-103", "USt-Satz %", "ram:CategoryTradeTax/ram:RateApplicablePercent").right(),
                f("BT-99", "Betrag", "ram:ActualAmount").right()));

        // ---- Positionen
        s.add(table("BG-25", "Rechnungspositionen", LINE_ITEM,
                f("BT-126", "Pos.", "ram:AssociatedDocumentLineDocument/ram:LineID").required(),
                f("BT-153", "Artikel", PRODUCT + "ram:Name").required(),
                f("BT-129", "Menge", "ram:SpecifiedLineTradeDelivery/ram:BilledQuantity").required().right(),
                f("BT-130", "Einheit", "ram:SpecifiedLineTradeDelivery/ram:BilledQuantity/@unitCode").required(),
                f("BT-146", "Einzelpreis (netto)", LA + "ram:NetPriceProductTradePrice/ram:ChargeAmount").required().right(),
                f("BT-152", "USt %", LS + "ram:ApplicableTradeTax/ram:RateApplicablePercent").right(),
                f("BT-131", "Nettobetrag", LS + "ram:SpecifiedTradeSettlementLineMonetarySummation/ram:LineTotalAmount").required().right())
                .details(
                        f("BT-154", "Beschreibung", PRODUCT + "ram:Description"),
                        f("BT-151", "USt-Kategorie", LS + "ram:ApplicableTradeTax/ram:CategoryCode").kind(Kind.VAT_CATEGORY).required(),
                        f("BT-155", "Artikelnummer (Verkäufer)", PRODUCT + "ram:SellerAssignedID"),
                        f("BT-156", "Artikelnummer (Käufer)", PRODUCT + "ram:BuyerAssignedID"),
                        f("BT-157", "Standardkennung (z. B. GTIN)", PRODUCT + "ram:GlobalID"),
                        f("BT-158", "Klassifikation", PRODUCT + "ram:DesignatedProductClassification/ram:ClassCode"),
                        f("BT-159", "Ursprungsland", PRODUCT + "ram:OriginTradeCountry/ram:ID"),
                        f("BT-160", "Eigenschaft", PRODUCT + "ram:ApplicableProductCharacteristic/ram:Description"),
                        f("BT-161", "Eigenschaft (Wert)", PRODUCT + "ram:ApplicableProductCharacteristic/ram:Value"),
                        f("BT-127", "Positionshinweis", "ram:AssociatedDocumentLineDocument/ram:IncludedNote/ram:Content"),
                        f("BT-128", "Objektkennung", LS + "ram:AdditionalReferencedDocument/ram:IssuerAssignedID"),
                        f("BT-132", "Bestellposition", LA + "ram:BuyerOrderReferencedDocument/ram:LineID"),
                        f("BT-133", "Buchungskonto", LS + "ram:ReceivableSpecifiedTradeAccountingAccount/ram:ID"),
                        f("BT-134", "Leistungszeitraum ab", LS + "ram:BillingSpecifiedPeriod/ram:StartDateTime" + DATE).date(),
                        f("BT-135", "Leistungszeitraum bis", LS + "ram:BillingSpecifiedPeriod/ram:EndDateTime" + DATE).date(),
                        f("BT-148", "Bruttopreis", LA + "ram:GrossPriceProductTradePrice/ram:ChargeAmount"),
                        f("BT-147", "Preisnachlass", LA + "ram:GrossPriceProductTradePrice/ram:AppliedTradeAllowanceCharge/ram:ActualAmount"),
                        // Laut Syntaxbindung am Nettopreis; manche Systeme schreiben sie an den Bruttopreis
                        f("BT-149", "Preisbasismenge", LA + "ram:NetPriceProductTradePrice/ram:BasisQuantity | "
                                + LA + "ram:GrossPriceProductTradePrice/ram:BasisQuantity"),
                        f("BT-150", "Einheit der Preisbasismenge", LA + "ram:NetPriceProductTradePrice/ram:BasisQuantity/@unitCode | "
                                + LA + "ram:GrossPriceProductTradePrice/ram:BasisQuantity/@unitCode"),
                        f("BT-136", "Nachlass", LS + "ram:SpecifiedTradeAllowanceCharge[ram:ChargeIndicator/udt:Indicator='false']/ram:ActualAmount"),
                        f("BT-139", "Nachlassgrund", LS + "ram:SpecifiedTradeAllowanceCharge[ram:ChargeIndicator/udt:Indicator='false']/ram:Reason"),
                        f("BT-141", "Abgabe", LS + "ram:SpecifiedTradeAllowanceCharge[ram:ChargeIndicator/udt:Indicator='true']/ram:ActualAmount"),
                        f("BT-144", "Abgabegrund", LS + "ram:SpecifiedTradeAllowanceCharge[ram:ChargeIndicator/udt:Indicator='true']/ram:Reason"))
                .always());

        // ---- Steuer und Summen
        s.add(table("BG-23", "Umsatzsteuer-Aufschlüsselung", ABS_S + "ram:ApplicableTradeTax",
                f("BT-118", "Kategorie", "ram:CategoryCode").kind(Kind.VAT_CATEGORY).required(),
                f("BT-119", "Satz %", "ram:RateApplicablePercent").right(),
                f("BT-116", "Steuerbasis", "ram:BasisAmount").required().right(),
                f("BT-117", "Steuerbetrag", "ram:CalculatedAmount").required().right(),
                f("BT-120", "Befreiungsgrund", "ram:ExemptionReason"),
                f("BT-121", "Befreiungscode", "ram:ExemptionReasonCode")).always());
        s.add(fields("BG-22", "Summen", ABS_S + "ram:SpecifiedTradeSettlementHeaderMonetarySummation",
                f("BT-106", "Summe der Positionsnettobeträge", "ram:LineTotalAmount").required(),
                f("BT-107", "Summe der Nachlässe", "ram:AllowanceTotalAmount"),
                f("BT-108", "Summe der Abgaben", "ram:ChargeTotalAmount"),
                f("BT-109", "Gesamtbetrag ohne USt", "ram:TaxBasisTotalAmount").required(),
                // Im Prädikat ist das Kontextelement TaxTotalAmount selbst, daher zwei Ebenen nach oben
                f("BT-110", "Gesamtbetrag der USt", "ram:TaxTotalAmount[@currencyID=../../ram:InvoiceCurrencyCode]").show(),
                f("BT-111", "USt in Steuerwährung", "ram:TaxTotalAmount[@currencyID=../../ram:TaxCurrencyCode]"),
                f("BT-112", "Gesamtbetrag mit USt", "ram:GrandTotalAmount").required(),
                f("BT-113", "Bereits gezahlt", "ram:TotalPrepaidAmount"),
                f("BT-114", "Rundungsbetrag", "ram:RoundingAmount"),
                f("BT-115", "Zahlbetrag", "ram:DuePayableAmount").required()).always());

        // ---- Anlagen
        s.add(table("BG-24", "Anlagen", ABS_A + "ram:AdditionalReferencedDocument[not(ram:TypeCode='130') and not(ram:TypeCode='50')]",
                f("BT-122", "Kennung", "ram:IssuerAssignedID"),
                f("BT-123", "Beschreibung", "ram:Name"),
                f("BT-124", "Adresse (URL)", "ram:URIID"),
                f("BT-125", "Eingebettete Datei", "ram:AttachmentBinaryObject/@filename")));

        return s;
    }
}
