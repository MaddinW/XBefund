package de.rechnungslupe.preview;

import java.util.List;

/**
 * Lesbare Darstellung einer E-Rechnung, gegliedert nach den Geschäftsgruppen (BG) und
 * Geschäftsbegriffen (BT) der EN 16931. Unabhängig davon, ob die Quelle UBL oder CII war.
 *
 * @param syntax   "UBL" oder "CII"
 * @param number   Rechnungsnummer (BT-1); kann leer sein
 * @param kind     Dokumenttyp als Text, z. B. "380 – Handelsrechnung"; kann leer sein
 * @param currency Rechnungswährung (BT-5); kann leer sein
 * @param blocks   Abschnitte in Anzeigereihenfolge
 */
public record InvoiceView(String syntax, String number, String kind, String currency, List<Block> blocks) {

    /** Pflichtangaben, die im XML fehlen, als "BT-1 Rechnungsnummer" (ohne Doppelte). */
    public List<String> missingMandatory() {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (Block block : blocks) {
            if (block instanceof FieldBlock fb) {
                for (Field f : fb.fields()) {
                    if (f.missing()) {
                        out.add(f.bt() + " " + f.label());
                    }
                }
            } else if (block instanceof TableBlock tb) {
                for (Row row : tb.rows()) {
                    for (int i : row.missing()) {
                        Column c = tb.columns().get(i);
                        out.add(c.bt() + " " + c.label());
                    }
                    for (Field d : row.details()) {
                        if (d.missing()) {
                            out.add(d.bt() + " " + d.label());
                        }
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    /** Ein Abschnitt der Vorschau. */
    public sealed interface Block permits FieldBlock, TableBlock {
        String bg();

        String title();
    }

    /**
     * Ein einzelnes Feld.
     *
     * @param bt      Nummer des Geschäftsbegriffs, z. B. "BT-31"
     * @param label   deutsche Bezeichnung
     * @param value   Wert; mehrere Werte sind durch Zeilenumbruch getrennt; leer, wenn nicht vorhanden
     * @param missing Pflichtfeld ohne Wert
     * @param shown   wird auch ohne Wert angezeigt (Hinweis "nicht angegeben")
     */
    public record Field(String bt, String label, String value, boolean missing, boolean shown) {
        public boolean hasValue() {
            return !value.isEmpty();
        }
    }

    /** Abschnitt aus untereinander stehenden Feldern. */
    public record FieldBlock(String bg, String title, List<Field> fields) implements Block {
    }

    /**
     * Spalte einer Tabelle.
     *
     * @param right rechtsbündig (Zahlen)
     */
    public record Column(String bt, String label, boolean right) {
    }

    /**
     * Zeile einer Tabelle.
     *
     * @param cells   Zellenwerte in Spaltenreihenfolge
     * @param details weitere Felder zu dieser Zeile (z. B. Artikelbeschreibung); nur befüllte
     * @param missing Pflichtspalten ohne Wert (Indizes)
     */
    public record Row(List<String> cells, List<Field> details, List<Integer> missing) {
    }

    /** Abschnitt als Tabelle (Positionen, Steueraufschlüsselung, …). */
    public record TableBlock(String bg, String title, List<Column> columns, List<Row> rows) implements Block {
    }
}
