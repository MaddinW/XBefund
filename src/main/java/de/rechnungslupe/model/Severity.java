package de.rechnungslupe.model;

public enum Severity {
    INFO, WARNING, ERROR, FATAL;

    public boolean isError() {
        return this == ERROR || this == FATAL;
    }
}
