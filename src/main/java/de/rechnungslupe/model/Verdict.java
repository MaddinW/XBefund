package de.rechnungslupe.model;

/** Ergebnis eines einzelnen Prüfers. */
public enum Verdict {
    VALID("gültig"),
    INVALID("ungültig"),
    NOT_APPLICABLE("nicht anwendbar");

    private final String label;

    Verdict(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
