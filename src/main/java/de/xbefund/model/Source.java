package de.xbefund.model;

/** Woher ein Befund stammt. */
public enum Source {
    MUSTANG("Mustang"),
    KOSIT("KoSIT"),
    XBEFUND("XBefund");

    private final String label;

    Source(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
