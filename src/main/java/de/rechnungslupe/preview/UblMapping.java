package de.rechnungslupe.preview;

import de.rechnungslupe.preview.Spec.Kind;

import java.util.ArrayList;
import java.util.List;

import static de.rechnungslupe.preview.Spec.F.f;
import static de.rechnungslupe.preview.Spec.fields;
import static de.rechnungslupe.preview.Spec.table;

/** Zuordnung der EN-16931-Geschäftsbegriffe zu UBL 2.1 (Invoice und CreditNote). */
final class UblMapping {

    private static final String ROOT = "/*";
    private static final String SELLER = "/*/cac:AccountingSupplierParty/cac:Party";
    private static final String BUYER = "/*/cac:AccountingCustomerParty/cac:Party";
    private static final String QTY = "(cbc:InvoicedQuantity | cbc:CreditedQuantity)";
    private static final String LINE = "/*/cac:InvoiceLine | /*/cac:CreditNoteLine";
    private static final String VAT_SCHEME = "[cac:TaxScheme/cbc:ID='VAT']";

    private UblMapping() {
    }

    static List<Spec> specs() {
        List<Spec> s = new ArrayList<>();

        s.add(fields("BG-2", "Rechnungskopf", ROOT,
                f("BT-24", "Spezifikationskennung", "cbc:CustomizationID").show(),
                f("BT-23", "Geschäftsprozess", "cbc:ProfileID"),
                f("BT-1", "Rechnungsnummer", "cbc:ID").required(),
                f("BT-2", "Rechnungsdatum", "cbc:IssueDate").required().date(),
                f("BT-3", "Rechnungstyp", "cbc:InvoiceTypeCode | cbc:CreditNoteTypeCode").required().kind(Kind.INVOICE_TYPE),
                f("BT-5", "Rechnungswährung", "cbc:DocumentCurrencyCode").required(),
                f("BT-6", "Steuerwährung", "cbc:TaxCurrencyCode"),
                f("BT-7", "Steuerdatum", "cbc:TaxPointDate").date(),
                f("BT-8", "Datumscode für die Steuer", "cac:InvoicePeriod/cbc:DescriptionCode"),
                f("BT-9", "Fälligkeitsdatum", "cbc:DueDate | cac:PaymentMeans/cbc:PaymentDueDate").date(),
                f("BT-10", "Käuferreferenz / Leitweg-ID", "cbc:BuyerReference").show(),
                f("BT-19", "Buchungskonto des Käufers", "cbc:AccountingCost"),
                f("BT-20", "Zahlungsbedingungen", "cac:PaymentTerms/cbc:Note")));

        // UBL führt den Betreff-Code (BT-21) als Präfix "#CODE#" im Text der Anmerkung
        s.add(fields("BG-1", "Anmerkungen", ROOT,
                f("BT-21", "Betreff-Code", "cbc:Note").kind(Kind.NOTE_SUBJECT),
                f("BT-22", "Anmerkung", "cbc:Note").kind(Kind.NOTE_TEXT)));

        s.add(fields("BG-14", "Rechnungszeitraum", "/*/cac:InvoicePeriod",
                f("BT-73", "Beginn", "cbc:StartDate").date(),
                f("BT-74", "Ende", "cbc:EndDate").date()));

        s.add(fields("", "Referenzen", ROOT,
                f("BT-11", "Projektnummer", "cac:ProjectReference/cbc:ID"),
                f("BT-12", "Vertragsnummer", "cac:ContractDocumentReference/cbc:ID"),
                f("BT-13", "Bestellnummer", "cac:OrderReference/cbc:ID"),
                f("BT-14", "Auftragsnummer", "cac:OrderReference/cbc:SalesOrderID"),
                f("BT-15", "Wareneingangsmeldung", "cac:ReceiptDocumentReference/cbc:ID"),
                f("BT-16", "Lieferavis", "cac:DespatchDocumentReference/cbc:ID"),
                f("BT-17", "Ausschreibung / Los", "cac:OriginatorDocumentReference/cbc:ID"),
                f("BT-18", "Objektkennung", "cac:AdditionalDocumentReference[cbc:DocumentTypeCode='130']/cbc:ID")));

        s.add(fields("BG-3", "Vorangegangene Rechnung", "/*/cac:BillingReference/cac:InvoiceDocumentReference",
                f("BT-25", "Rechnungsnummer", "cbc:ID").show(),
                f("BT-26", "Rechnungsdatum", "cbc:IssueDate").date()));

        // ---- Verkäufer
        s.add(fields("BG-4", "Verkäufer", SELLER,
                f("BT-27", "Name", "cac:PartyLegalEntity/cbc:RegistrationName").required(),
                f("BT-28", "Handelsname", "cac:PartyName/cbc:Name"),
                f("BT-29", "Kennung", "cac:PartyIdentification/cbc:ID[not(@schemeID='SEPA')]").show(),
                f("BT-30", "Handelsregister-/Registernummer", "cac:PartyLegalEntity/cbc:CompanyID").show(),
                f("BT-31", "USt-IdNr.", "cac:PartyTaxScheme" + VAT_SCHEME + "/cbc:CompanyID").show(),
                f("BT-32", "Steuernummer", "cac:PartyTaxScheme[not(cac:TaxScheme/cbc:ID='VAT')]/cbc:CompanyID").show(),
                f("BT-33", "Rechtliche Informationen", "cac:PartyLegalEntity/cbc:CompanyLegalForm"),
                f("BT-34", "Elektronische Adresse", "cbc:EndpointID").show()).always());
        s.add(fields("BG-5", "Verkäufer – Anschrift", SELLER + "/cac:PostalAddress",
                f("BT-35", "Straße", "cbc:StreetName"),
                f("BT-36", "Adresszeile 2", "cbc:AdditionalStreetName"),
                f("BT-162", "Adresszeile 3", "cac:AddressLine/cbc:Line"),
                f("BT-38", "Postleitzahl", "cbc:PostalZone"),
                f("BT-37", "Ort", "cbc:CityName"),
                f("BT-39", "Region", "cbc:CountrySubentity"),
                f("BT-40", "Land", "cac:Country/cbc:IdentificationCode").required()).always());
        s.add(fields("BG-6", "Verkäufer – Kontakt", SELLER + "/cac:Contact",
                f("BT-41", "Name", "cbc:Name"),
                f("BT-42", "Telefon", "cbc:Telephone"),
                f("BT-43", "E-Mail", "cbc:ElectronicMail")));

        // ---- Käufer
        s.add(fields("BG-7", "Käufer", BUYER,
                f("BT-44", "Name", "cac:PartyLegalEntity/cbc:RegistrationName").required(),
                f("BT-45", "Handelsname", "cac:PartyName/cbc:Name"),
                f("BT-46", "Kennung", "cac:PartyIdentification/cbc:ID"),
                f("BT-47", "Handelsregister-/Registernummer", "cac:PartyLegalEntity/cbc:CompanyID"),
                f("BT-48", "USt-IdNr.", "cac:PartyTaxScheme" + VAT_SCHEME + "/cbc:CompanyID"),
                f("BT-49", "Elektronische Adresse", "cbc:EndpointID").show()).always());
        s.add(fields("BG-8", "Käufer – Anschrift", BUYER + "/cac:PostalAddress",
                f("BT-50", "Straße", "cbc:StreetName"),
                f("BT-51", "Adresszeile 2", "cbc:AdditionalStreetName"),
                f("BT-163", "Adresszeile 3", "cac:AddressLine/cbc:Line"),
                f("BT-53", "Postleitzahl", "cbc:PostalZone"),
                f("BT-52", "Ort", "cbc:CityName"),
                f("BT-54", "Region", "cbc:CountrySubentity"),
                f("BT-55", "Land", "cac:Country/cbc:IdentificationCode").required()).always());
        s.add(fields("BG-9", "Käufer – Kontakt", BUYER + "/cac:Contact",
                f("BT-56", "Name", "cbc:Name"),
                f("BT-57", "Telefon", "cbc:Telephone"),
                f("BT-58", "E-Mail", "cbc:ElectronicMail")));

        // ---- Weitere Beteiligte
        s.add(fields("BG-10", "Zahlungsempfänger", "/*/cac:PayeeParty",
                f("BT-59", "Name", "cac:PartyName/cbc:Name"),
                f("BT-60", "Kennung", "cac:PartyIdentification/cbc:ID"),
                f("BT-61", "Registernummer", "cac:PartyLegalEntity/cbc:CompanyID")));
        s.add(fields("BG-11", "Steuervertreter des Verkäufers", "/*/cac:TaxRepresentativeParty",
                f("BT-62", "Name", "cac:PartyName/cbc:Name"),
                f("BT-63", "USt-IdNr.", "cac:PartyTaxScheme/cbc:CompanyID")));
        s.add(fields("BG-12", "Steuervertreter – Anschrift", "/*/cac:TaxRepresentativeParty/cac:PostalAddress",
                f("BT-64", "Straße", "cbc:StreetName"),
                f("BT-65", "Adresszeile 2", "cbc:AdditionalStreetName"),
                f("BT-164", "Adresszeile 3", "cac:AddressLine/cbc:Line"),
                f("BT-67", "Postleitzahl", "cbc:PostalZone"),
                f("BT-66", "Ort", "cbc:CityName"),
                f("BT-68", "Region", "cbc:CountrySubentity"),
                f("BT-69", "Land", "cac:Country/cbc:IdentificationCode")));

        // ---- Lieferung
        s.add(fields("BG-13", "Lieferung", "/*/cac:Delivery",
                f("BT-70", "Name des Empfängers", "cac:DeliveryParty/cac:PartyName/cbc:Name"),
                f("BT-71", "Lieferort (Kennung)", "cac:DeliveryLocation/cbc:ID"),
                f("BT-72", "Lieferdatum", "cbc:ActualDeliveryDate").date()));
        s.add(fields("BG-15", "Lieferanschrift", "/*/cac:Delivery/cac:DeliveryLocation/cac:Address",
                f("BT-75", "Straße", "cbc:StreetName"),
                f("BT-76", "Adresszeile 2", "cbc:AdditionalStreetName"),
                f("BT-165", "Adresszeile 3", "cac:AddressLine/cbc:Line"),
                f("BT-78", "Postleitzahl", "cbc:PostalZone"),
                f("BT-77", "Ort", "cbc:CityName"),
                f("BT-79", "Region", "cbc:CountrySubentity"),
                f("BT-80", "Land", "cac:Country/cbc:IdentificationCode")));

        // ---- Zahlung
        s.add(fields("BG-16", "Zahlungsanweisung", "/*/cac:PaymentMeans",
                f("BT-81", "Zahlungsart", "cbc:PaymentMeansCode").kind(Kind.PAYMENT_MEANS).show(),
                f("BT-82", "Zahlungsart (Text)", "cbc:PaymentMeansCode/@name"),
                f("BT-83", "Verwendungszweck", "cbc:PaymentID"),
                f("BT-84", "IBAN / Kontonummer", "cac:PayeeFinancialAccount/cbc:ID"),
                f("BT-85", "Kontoinhaber", "cac:PayeeFinancialAccount/cbc:Name"),
                f("BT-86", "BIC", "cac:PayeeFinancialAccount/cac:FinancialInstitutionBranch/cbc:ID"),
                f("BT-87", "Kartennummer (Ende)", "cac:CardAccount/cbc:PrimaryAccountNumberID"),
                f("BT-88", "Karteninhaber", "cac:CardAccount/cbc:HolderName"),
                f("BT-89", "Mandatsreferenz", "cac:PaymentMandate/cbc:ID"),
                f("BT-90", "Gläubiger-Identifikationsnummer", SELLER + "/cac:PartyIdentification/cbc:ID[@schemeID='SEPA']"),
                f("BT-91", "Belastetes Konto (IBAN)", "cac:PaymentMandate/cac:PayerFinancialAccount/cbc:ID")));

        // ---- Nachlässe und Abgaben auf Dokumentebene
        s.add(table("BG-20", "Nachlässe auf Dokumentebene", "/*/cac:AllowanceCharge[cbc:ChargeIndicator='false']",
                f("BT-97", "Grund", "cbc:AllowanceChargeReason"),
                f("BT-98", "Code", "cbc:AllowanceChargeReasonCode"),
                f("BT-93", "Basisbetrag", "cbc:BaseAmount").right(),
                f("BT-94", "Prozentsatz", "cbc:MultiplierFactorNumeric").right(),
                f("BT-96", "USt-Satz %", "cac:TaxCategory/cbc:Percent").right(),
                f("BT-92", "Betrag", "cbc:Amount").right()));
        s.add(table("BG-21", "Abgaben auf Dokumentebene", "/*/cac:AllowanceCharge[cbc:ChargeIndicator='true']",
                f("BT-104", "Grund", "cbc:AllowanceChargeReason"),
                f("BT-105", "Code", "cbc:AllowanceChargeReasonCode"),
                f("BT-100", "Basisbetrag", "cbc:BaseAmount").right(),
                f("BT-101", "Prozentsatz", "cbc:MultiplierFactorNumeric").right(),
                f("BT-103", "USt-Satz %", "cac:TaxCategory/cbc:Percent").right(),
                f("BT-99", "Betrag", "cbc:Amount").right()));

        // ---- Positionen
        s.add(table("BG-25", "Rechnungspositionen", LINE,
                f("BT-126", "Pos.", "cbc:ID").required(),
                f("BT-153", "Artikel", "cac:Item/cbc:Name").required(),
                f("BT-129", "Menge", QTY).required().right(),
                f("BT-130", "Einheit", QTY + "/@unitCode").required(),
                f("BT-146", "Einzelpreis (netto)", "cac:Price/cbc:PriceAmount").required().right(),
                f("BT-152", "USt %", "cac:Item/cac:ClassifiedTaxCategory/cbc:Percent").right(),
                f("BT-131", "Nettobetrag", "cbc:LineExtensionAmount").required().right())
                .details(
                        f("BT-154", "Beschreibung", "cac:Item/cbc:Description"),
                        f("BT-151", "USt-Kategorie", "cac:Item/cac:ClassifiedTaxCategory/cbc:ID").kind(Kind.VAT_CATEGORY).required(),
                        f("BT-155", "Artikelnummer (Verkäufer)", "cac:Item/cac:SellersItemIdentification/cbc:ID"),
                        f("BT-156", "Artikelnummer (Käufer)", "cac:Item/cac:BuyersItemIdentification/cbc:ID"),
                        f("BT-157", "Standardkennung (z. B. GTIN)", "cac:Item/cac:StandardItemIdentification/cbc:ID"),
                        f("BT-158", "Klassifikation", "cac:Item/cac:CommodityClassification/cbc:ItemClassificationCode"),
                        f("BT-159", "Ursprungsland", "cac:Item/cac:OriginCountry/cbc:IdentificationCode"),
                        f("BT-160", "Eigenschaft", "cac:Item/cac:AdditionalItemProperty/cbc:Name"),
                        f("BT-161", "Eigenschaft (Wert)", "cac:Item/cac:AdditionalItemProperty/cbc:Value"),
                        f("BT-127", "Positionshinweis", "cbc:Note"),
                        f("BT-128", "Objektkennung", "cac:DocumentReference/cbc:ID"),
                        f("BT-132", "Bestellposition", "cac:OrderLineReference/cbc:LineID"),
                        f("BT-133", "Buchungskonto", "cbc:AccountingCost"),
                        f("BT-134", "Leistungszeitraum ab", "cac:InvoicePeriod/cbc:StartDate").date(),
                        f("BT-135", "Leistungszeitraum bis", "cac:InvoicePeriod/cbc:EndDate").date(),
                        f("BT-148", "Bruttopreis", "cac:Price/cac:AllowanceCharge/cbc:BaseAmount"),
                        f("BT-147", "Preisnachlass", "cac:Price/cac:AllowanceCharge/cbc:Amount"),
                        f("BT-149", "Preisbasismenge", "cac:Price/cbc:BaseQuantity"),
                        f("BT-150", "Einheit der Preisbasismenge", "cac:Price/cbc:BaseQuantity/@unitCode"),
                        f("BT-136", "Nachlass", "cac:AllowanceCharge[cbc:ChargeIndicator='false']/cbc:Amount"),
                        f("BT-139", "Nachlassgrund", "cac:AllowanceCharge[cbc:ChargeIndicator='false']/cbc:AllowanceChargeReason"),
                        f("BT-141", "Abgabe", "cac:AllowanceCharge[cbc:ChargeIndicator='true']/cbc:Amount"),
                        f("BT-144", "Abgabegrund", "cac:AllowanceCharge[cbc:ChargeIndicator='true']/cbc:AllowanceChargeReason"))
                .always());

        // ---- Steuer und Summen
        s.add(table("BG-23", "Umsatzsteuer-Aufschlüsselung", "/*/cac:TaxTotal/cac:TaxSubtotal",
                f("BT-118", "Kategorie", "cac:TaxCategory/cbc:ID").kind(Kind.VAT_CATEGORY).required(),
                f("BT-119", "Satz %", "cac:TaxCategory/cbc:Percent").right(),
                f("BT-116", "Steuerbasis", "cbc:TaxableAmount").required().right(),
                f("BT-117", "Steuerbetrag", "cbc:TaxAmount").required().right(),
                f("BT-120", "Befreiungsgrund", "cac:TaxCategory/cbc:TaxExemptionReason"),
                f("BT-121", "Befreiungscode", "cac:TaxCategory/cbc:TaxExemptionReasonCode")).always());
        s.add(fields("BG-22", "Summen", "/*/cac:LegalMonetaryTotal",
                f("BT-106", "Summe der Positionsnettobeträge", "cbc:LineExtensionAmount").required(),
                f("BT-107", "Summe der Nachlässe", "cbc:AllowanceTotalAmount"),
                f("BT-108", "Summe der Abgaben", "cbc:ChargeTotalAmount"),
                f("BT-109", "Gesamtbetrag ohne USt", "cbc:TaxExclusiveAmount").required(),
                f("BT-110", "Gesamtbetrag der USt", "/*/cac:TaxTotal/cbc:TaxAmount[@currencyID=/*/cbc:DocumentCurrencyCode]").show(),
                f("BT-111", "USt in Steuerwährung", "/*/cac:TaxTotal/cbc:TaxAmount[@currencyID=/*/cbc:TaxCurrencyCode]"),
                f("BT-112", "Gesamtbetrag mit USt", "cbc:TaxInclusiveAmount").required(),
                f("BT-113", "Bereits gezahlt", "cbc:PrepaidAmount"),
                f("BT-114", "Rundungsbetrag", "cbc:PayableRoundingAmount"),
                f("BT-115", "Zahlbetrag", "cbc:PayableAmount").required()).always());

        // ---- Anlagen
        s.add(table("BG-24", "Anlagen", "/*/cac:AdditionalDocumentReference[not(cbc:DocumentTypeCode='130')]",
                f("BT-122", "Kennung", "cbc:ID"),
                f("BT-123", "Beschreibung", "cbc:DocumentDescription"),
                f("BT-124", "Adresse (URL)", "cac:Attachment/cac:ExternalReference/cbc:URI"),
                f("BT-125", "Eingebettete Datei", "cac:Attachment/cbc:EmbeddedDocumentBinaryObject/@filename")));

        return s;
    }
}
