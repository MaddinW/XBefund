package de.rechnungslupe.model;

/** Woher ein Befund stammt. */
public enum Source {
    MUSTANG("Mustang"),
    KOSIT("KoSIT"),
    RECHNUNGSLUPE("Rechnungslupe");

    private final String label;

    Source(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
