package de.rechnungslupe.preview;

import java.util.List;

/** Beschreibung eines Abschnitts: wo er im XML liegt und welche Felder er enthält. */
final class Spec {

    /** Wie ein Wert für die Anzeige aufbereitet wird. */
    enum Kind {
        TEXT, DATE, INVOICE_TYPE, VAT_CATEGORY, PAYMENT_MEANS,
        /** UBL-Anmerkung "#CODE#Text": nur der Code (BT-21). */
        NOTE_SUBJECT,
        /** UBL-Anmerkung "#CODE#Text": nur der Text (BT-22). */
        NOTE_TEXT
    }

    /** Ein Feld: BT-Nummer, Bezeichnung und XPath relativ zum Kontextknoten des Abschnitts. */
    record F(String bt, String label, String xpath, Kind kind, boolean isRequired, boolean isShown, boolean isRight) {

        static F f(String bt, String label, String xpath) {
            return new F(bt, label, xpath, Kind.TEXT, false, false, false);
        }

        /** Pflichtfeld: ohne Wert wird "fehlt" angezeigt. */
        F required() {
            return new F(bt, label, xpath, kind, true, true, isRight);
        }

        /** Wird auch ohne Wert angezeigt ("nicht angegeben"). */
        F show() {
            return new F(bt, label, xpath, kind, isRequired, true, isRight);
        }

        F right() {
            return new F(bt, label, xpath, kind, isRequired, isShown, true);
        }

        F kind(Kind k) {
            return new F(bt, label, xpath, k, isRequired, isShown, isRight);
        }

        F date() {
            return kind(Kind.DATE);
        }
    }

    final String bg;
    final String title;
    final String context;
    final boolean table;
    final boolean always;
    final List<F> fields;
    final List<F> details;

    private Spec(String bg, String title, String context, boolean table, boolean always, List<F> fields, List<F> details) {
        this.bg = bg;
        this.title = title;
        this.context = context;
        this.table = table;
        this.always = always;
        this.fields = fields;
        this.details = details;
    }

    /** Felder untereinander; ein Abschnitt je Treffer des Kontext-XPath. */
    static Spec fields(String bg, String title, String context, F... fields) {
        return new Spec(bg, title, context, false, false, List.of(fields), List.of());
    }

    /** Tabelle mit einer Zeile je Treffer des Kontext-XPath. */
    static Spec table(String bg, String title, String context, F... columns) {
        return new Spec(bg, title, context, true, false, List.of(columns), List.of());
    }

    /** Abschnitt wird auch gezeigt, wenn es ihn im XML nicht gibt (Pflichtabschnitt). */
    Spec always() {
        return new Spec(bg, title, context, table, true, fields, details);
    }

    /** Weitere Felder je Tabellenzeile, die unter der Zeile stehen. */
    Spec details(F... details) {
        return new Spec(bg, title, context, table, always, fields, List.of(details));
    }
}
