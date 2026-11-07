package de.rechnungslupe.regression;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;
import de.rechnungslupe.engine.InvoiceValidator;
import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.ValidationResult;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Regressionstest über die Beispielrechnungen in samples/.
 * <pre>
 *   --update   aktuelle Ergebnisse als Referenz speichern (regression/baseline.tsv)
 *   --check    aktuelle Ergebnisse mit der Referenz vergleichen (Standard); Exit 1 bei Abweichungen
 * </pre>
 * Verglichen werden je Datei: Urteil beider Prüfer, Anzahl der Befunde je Schweregrad und
 * die Menge der (Prüfer, Schweregrad, Regel-ID)-Kombinationen. Meldungstexte gehören bewusst nicht dazu.
 */
public final class Regression {

    private static final Path BASELINE = Paths.get("regression", "baseline.tsv");
    private static final Path SAMPLES = Paths.get("samples");
    private static final Logger VERAPDF_LOG = Logger.getLogger("org.verapdf");

    public static void main(String[] args) throws Exception {
        VERAPDF_LOG.setLevel(Level.SEVERE);
        boolean update = args.length > 0 && args[0].equals("--update");
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);

        AppPaths paths = AppPaths.fromSystem();
        String problem = paths.checkInstallation();
        if (problem != null) {
            out.println(problem);
            System.exit(2);
        }
        List<Path> files = collect();
        if (files.isEmpty()) {
            out.println("Keine Beispieldateien unter " + SAMPLES.toAbsolutePath());
            System.exit(2);
        }
        AppInfo.Versions versions = AppInfo.detect(paths);
        out.printf("Prüfe %d Dateien mit %s …%n", files.size(), versions.summary());

        Map<String, String> current = run(paths, files);
        String resultsPath = System.getProperty("regression.results");
        if (resultsPath != null) {
            List<String> rows = new ArrayList<>();
            rows.add("# " + versions.summary());
            current.forEach((k, v) -> rows.add(k + "\t" + v));
            Path output = Paths.get(resultsPath).toAbsolutePath();
            Files.createDirectories(output.getParent());
            Files.write(output, rows, StandardCharsets.UTF_8);
        }
        out.printf("Dateiausnahmen: %d; fatale Anwendungsbefunde: %d%n",
                current.values().stream().filter(v -> v.startsWith("FEHLER\t")).count(),
                current.values().stream().filter(v -> v.contains("R:F:")).count());

        if (update) {
            List<String> lines = new ArrayList<>();
            lines.add("# " + versions.summary());
            current.forEach((k, v) -> lines.add(k + "\t" + v));
            Files.createDirectories(BASELINE.getParent());
            Files.write(BASELINE, lines, StandardCharsets.UTF_8);
            out.printf("Referenz gespeichert: %s (%d Dateien)%n", BASELINE, current.size());
            return;
        }
        System.exit(compare(out, current, versions));
    }

    private static List<Path> collect() throws IOException {
        List<Path> files = new ArrayList<>();
        addAll(files, SAMPLES.resolve("xrechnung-testsuite/src/test/business-cases"), ".xml");
        addAll(files, SAMPLES.resolve("mustang"), ".xml", ".pdf");
        Collections.sort(files);
        return files;
    }

    private static void addAll(List<Path> into, Path dir, String... extensions) throws IOException {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(Files::isRegularFile)
                    .filter(p -> !p.toString().replace('\\', '/').contains("/.git/"))
                    .filter(p -> !p.getFileName().toString().endsWith("-report.xml"))
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        for (String e : extensions) {
                            if (n.endsWith(e)) {
                                return true;
                            }
                        }
                        return false;
                    })
                    .forEach(into::add);
        }
    }

    private static Map<String, String> run(AppPaths paths, List<Path> files) throws Exception {
        Map<String, String> results = new TreeMap<>();
        // Ein gemeinsamer Validator (und damit ein KoSIT-Dienst); zwei Threads schonen den Rechner.
        ExecutorService pool = Executors.newFixedThreadPool(2);
        InvoiceValidator validator = new InvoiceValidator(paths);
        List<Future<String[]>> futures = new ArrayList<>();
        for (Path f : files) {
            futures.add(pool.submit(() -> new String[]{key(f), describe(validator, f)}));
        }
        for (Future<String[]> fu : futures) {
            String[] kv = fu.get();
            results.put(kv[0], kv[1]);
        }
        pool.shutdown();
        return results;
    }

    private static String key(Path file) {
        return SAMPLES.relativize(file).toString().replace('\\', '/');
    }

    private static String describe(InvoiceValidator validator, Path file) {
        try {
            ValidationResult r = validator.validate(file);
            List<String> sig = new ArrayList<>();
            for (Finding f : r.findings()) {
                sig.add(f.source().name().charAt(0) + ":" + f.severity().name().charAt(0) + ":"
                        + (f.ruleId().isBlank() ? "-" : f.ruleId()));
            }
            Collections.sort(sig);
            return r.mustang() + "\t" + r.kosit() + "\t"
                    + (r.count(Severity.ERROR) + r.count(Severity.FATAL)) + "/" + r.count(Severity.WARNING) + "/"
                    + r.count(Severity.INFO) + "\t" + String.join(",", sig);
        } catch (Exception e) {
            return "FEHLER\t-\t-\t" + e.getClass().getSimpleName();
        }
    }

    private static int compare(PrintStream out, Map<String, String> current, AppInfo.Versions versions) throws IOException {
        if (!Files.isRegularFile(BASELINE)) {
            out.println("Keine Referenz vorhanden. Erst mit --update erzeugen.");
            return 2;
        }
        Map<String, String> baseline = new TreeMap<>();
        String baselineVersions = "";
        for (String line : Files.readAllLines(BASELINE, StandardCharsets.UTF_8)) {
            if (line.startsWith("# ")) {
                baselineVersions = line.substring(2);
            } else if (!line.isBlank()) {
                int tab = line.indexOf('\t');
                baseline.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }

        int changed = 0;
        for (var e : current.entrySet()) {
            String old = baseline.get(e.getKey());
            if (old == null) {
                out.println("NEU        " + e.getKey());
                changed++;
            } else if (!old.equals(e.getValue())) {
                changed++;
                out.println("GEÄNDERT   " + e.getKey());
                printDiff(out, old, e.getValue());
            }
        }
        for (String k : baseline.keySet()) {
            if (!current.containsKey(k)) {
                out.println("FEHLT      " + k);
                changed++;
            }
        }

        out.println();
        out.println("Referenz:  " + baselineVersions);
        out.println("Aktuell:   " + versions.summary());
        out.printf("%d Dateien geprüft, %d Abweichung(en) zur Referenz.%n", current.size(), changed);
        return changed == 0 ? 0 : 1;
    }

    private static void printDiff(PrintStream out, String old, String now) {
        String[] o = old.split("\t", -1);
        String[] n = now.split("\t", -1);
        if (!o[0].equals(n[0]) || !o[1].equals(n[1])) {
            out.printf("           Urteil Mustang %s -> %s, KoSIT %s -> %s%n", o[0], n[0], o[1], n[1]);
        }
        if (!o[2].equals(n[2])) {
            out.printf("           Fehler/Warnungen/Hinweise %s -> %s%n", o[2], n[2]);
        }
        List<String> oldRules = new ArrayList<>(List.of(o.length > 3 ? o[3].split(",") : new String[0]));
        List<String> newRules = new ArrayList<>(List.of(n.length > 3 ? n[3].split(",") : new String[0]));
        List<String> removed = new ArrayList<>(oldRules);
        newRules.forEach(removed::remove);
        List<String> added = new ArrayList<>(newRules);
        oldRules.forEach(added::remove);
        removed.removeIf(rule -> rule.isBlank());
        added.removeIf(rule -> rule.isBlank());
        if (!removed.isEmpty()) {
            out.println("           weggefallen: " + String.join(", ", removed));
        }
        if (!added.isEmpty()) {
            out.println("           hinzugekommen: " + String.join(", ", added));
        }
    }
}
