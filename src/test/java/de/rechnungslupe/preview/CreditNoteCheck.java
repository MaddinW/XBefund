package de.rechnungslupe.preview;

import de.rechnungslupe.preview.InvoiceView.Block;
import de.rechnungslupe.preview.InvoiceView.Field;
import de.rechnungslupe.preview.InvoiceView.FieldBlock;
import de.rechnungslupe.preview.InvoiceView.Row;
import de.rechnungslupe.preview.InvoiceView.TableBlock;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** Entwicklungshilfe: gibt Kopfdaten, Positionen und Summen einer Rechnung/Gutschrift als Text aus. */
public final class CreditNoteCheck {

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        for (String a : args) {
            InvoiceView v = InvoiceParser.parse(Files.readAllBytes(Paths.get(a)));
            out.println("== " + Paths.get(a).getFileName() + "  [" + v.syntax() + "]  Nr=" + v.number() + "  Typ=" + v.kind());
            for (Block b : v.blocks()) {
                if (b instanceof FieldBlock fb && (b.bg().equals("BG-22"))) {
                    for (Field f : fb.fields()) {
                        out.println("   " + f.bt() + " " + f.label() + " = " + (f.value().isEmpty() ? (f.missing() ? "FEHLT" : "-") : f.value()));
                    }
                } else if (b instanceof TableBlock tb && b.bg().equals("BG-25")) {
                    for (Row r : tb.rows()) {
                        out.println("   Pos " + String.join(" | ", r.cells()) + (r.missing().isEmpty() ? "" : "   FEHLT: " + r.missing()));
                    }
                }
            }
            out.println("   Fehlende Pflichtangaben: " + v.missingMandatory());
        }
    }
}
