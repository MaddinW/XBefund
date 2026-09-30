package de.rechnungslupe.model;

/**
 * Ein einzelner Prüfbefund.
 *
 * @param ruleId   Regel-ID, z. B. "BR-DE-15"; kann leer sein
 * @param location Fundstelle (XPath oder Abschnitt); kann leer sein
 * @param area     Prüfbereich, z. B. "xr", "fx", "pdf", "XSD", "Schematron"
 */
public record Finding(Source source, Severity severity, String ruleId, String message, String location, String area) {

    public Finding {
        ruleId = ruleId == null ? "" : ruleId;
        message = message == null ? "" : message;
        location = location == null ? "" : location;
        area = area == null ? "" : area;
    }
}
