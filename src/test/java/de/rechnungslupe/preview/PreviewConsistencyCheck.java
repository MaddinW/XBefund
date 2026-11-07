package de.rechnungslupe.preview;

import de.rechnungslupe.preview.InvoiceView.Block;
import de.rechnungslupe.preview.InvoiceView.Field;
import de.rechnungslupe.preview.InvoiceView.FieldBlock;
import de.rechnungslupe.preview.InvoiceView.Row;
import de.rechnungslupe.preview.InvoiceView.TableBlock;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Entwicklungshilfe: vergleicht für alle Rechnungen der KoSIT-Testsuite, die als UBL und als CII mit
 * gleichem Inhalt vorliegen, die BT-Werte beider Fassungen. Abweichungen deuten auf Fehler in der
 * Zuordnung hin. Aufruf: Klasse ausführen, optional mit Ordner der Testsuite als Argument.
 */
public final class PreviewConsistencyCheck {

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Path root = Paths.get(args.length > 0 ? args[0] : "samples/xrechnung-testsuite/src/test/business-cases");
        List<Path> ubl;
        try (Stream<Path> w = Files.walk(root)) {
            ubl = w.filter(p -> p.getFileName().toString().endsWith("_ubl.xml")).sorted().toList();
        }
        int pairs = 0;
        int identical = 0;
        int unparsable = 0;
        TreeMap<String, Integer> differingBts = new TreeMap<>();
        Map<String, String> examples = new TreeMap<>();
        for (Path u : ubl) {
            Path c = u.resolveSibling(u.getFileName().toString().replace("_ubl.xml", "_uncefact.xml"));
            if (!Files.isRegularFile(c)) {
                continue;
            }
            pairs++;
            Map<String, String> a;
            Map<String, String> b;
            try {
                a = flatten(InvoiceParser.parse(Files.readAllBytes(u)));
                b = flatten(InvoiceParser.parse(Files.readAllBytes(c)));
            } catch (Exception e) {
                unparsable++;
                out.println("NICHT LESBAR " + u.getFileName() + ": " + e.getMessage());
                continue;
            }
            TreeSet<String> keys = new TreeSet<>(a.keySet());
            keys.addAll(b.keySet());
            boolean same = true;
            for (String k : keys) {
                String x = a.getOrDefault(k, "");
                String y = b.getOrDefault(k, "");
                if (!sameValue(x, y)) {
                    same = false;
                    String bt = k.replaceFirst("^.*?(BT-\\d+)$", "$1");
                    differingBts.merge(bt, 1, (previous, increment) -> previous + increment);
                    examples.putIfAbsent(bt, u.getFileName().toString().replace("_ubl.xml", "")
                            + "  UBL=[" + shorten(x) + "]  CII=[" + shorten(y) + "]");
                }
            }
            if (same) {
                identical++;
            }
        }
        out.printf("Paare: %d, vollständig gleich: %d, nicht lesbar: %d%n%n", pairs, identical, unparsable);
        out.println("Abweichungen je BT (Anzahl Rechnungen) mit einem Beispiel:");
        differingBts.forEach((bt, n) -> out.printf("%-8s %3d   %s%n", bt, n, examples.get(bt)));
    }

    /** Zahlen werden numerisch verglichen (19 = 19.00), alles andere als Text. */
    private static boolean sameValue(String x, String y) {
        if (x.equals(y)) {
            return true;
        }
        try {
            return new java.math.BigDecimal(x).compareTo(new java.math.BigDecimal(y)) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Alle Werte als Map "Abschnitt/BT" bzw. "Tabelle/Zeile/BT" → Wert. Wiederholte Abschnitte werden gezählt. */
    static Map<String, String> flatten(InvoiceView view) {
        Map<String, String> m = new TreeMap<>();
        for (Block block : view.blocks()) {
            String base = block.bg().isEmpty() ? block.title() : block.bg();
            if (block instanceof FieldBlock fb) {
                // Nur BT-Nummern verwenden; der Abschnittstitel kann je Syntax (z. B. nummeriert) abweichen
                for (Field f : fb.fields()) {
                    if (f.hasValue()) {
                        m.put(f.bt(), f.value());
                    }
                }
            } else if (block instanceof TableBlock tb) {
                int r = 1;
                for (Row row : tb.rows()) {
                    for (int i = 0; i < row.cells().size(); i++) {
                        String v = row.cells().get(i);
                        if (!v.isEmpty()) {
                            m.put(base + "#" + r + "/" + tb.columns().get(i).bt(), v);
                        }
                    }
                    for (Field d : row.details()) {
                        m.put(base + "#" + r + "/" + d.bt(), d.value());
                    }
                    r++;
                }
            }
        }
        return m;
    }

    private static String shorten(String s) {
        String one = s.replace("\n", " | ");
        return one.length() > 70 ? one.substring(0, 67) + "..." : one;
    }

    static boolean unused() throws IOException {
        return false;
    }
}
