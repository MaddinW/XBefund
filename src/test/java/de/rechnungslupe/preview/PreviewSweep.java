package de.rechnungslupe.preview;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Entwicklungshilfe: wendet die Vorschau auf alle Beispieldateien unter samples/ an und meldet,
 * wie viele lesbar sind, welche nicht, und ob Absturz-Fälle auftreten.
 */
public final class PreviewSweep {

    private static final Logger VERAPDF = Logger.getLogger("org.verapdf");

    public static void main(String[] args) throws Exception {
        VERAPDF.setLevel(Level.SEVERE);
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        List<Path> files = new ArrayList<>();
        try (Stream<Path> w = Files.walk(Paths.get(args.length > 0 ? args[0] : "samples"))) {
            w.filter(Files::isRegularFile)
                    .filter(p -> !p.toString().replace('\\', '/').contains("/.git/"))
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return (n.endsWith(".xml") && !n.endsWith("-report.xml")) || n.endsWith(".pdf");
                    })
                    .sorted().forEach(files::add);
        }
        int ok = 0;
        int noInvoice = 0;
        int crashed = 0;
        int withMissing = 0;
        TreeMap<String, Integer> reasons = new TreeMap<>();
        long slowest = 0;
        String slowestFile = "";
        for (Path f : files) {
            long t = System.nanoTime();
            try {
                InvoiceView v = InvoiceParser.parse(InvoiceSource.xmlBytes(f));
                PreviewHtml.render(v, f.getFileName().toString());
                PreviewPdf.buildFo(v, f.getFileName().toString(), "x");
                ok++;
                if (!v.missingMandatory().isEmpty()) {
                    withMissing++;
                }
            } catch (InvoiceParser.UnsupportedInvoiceException | java.io.IOException e) {
                noInvoice++;
                reasons.merge(e.getMessage().replaceAll("\\(Wurzelelement: .*?\\)", "(…)").split("\\.")[0], 1, (previous, increment) -> previous + increment);
            } catch (Throwable e) {
                crashed++;
                out.println("ABSTURZ " + f + ": " + e);
            }
            long ms = (System.nanoTime() - t) / 1_000_000;
            if (ms > slowest) {
                slowest = ms;
                slowestFile = f.getFileName().toString();
            }
        }
        out.printf("Dateien: %d, Vorschau möglich: %d (davon mit fehlenden Pflichtangaben: %d), keine Rechnung/nicht lesbar: %d, Abstürze: %d%n",
                files.size(), ok, withMissing, noInvoice, crashed);
        reasons.forEach((k, n) -> out.printf("   %3d × %s%n", n, k));
        out.printf("Langsamste Datei: %s (%d ms)%n", slowestFile, slowest);
    }
}
