package de.xbefund;

import de.xbefund.engine.InvoiceValidator;
import de.xbefund.model.Finding;
import de.xbefund.model.Severity;
import de.xbefund.model.ValidationResult;
import de.xbefund.preview.InvoiceParser;
import de.xbefund.preview.InvoiceSource;
import de.xbefund.preview.InvoiceView;
import de.xbefund.preview.PreviewPdf;
import de.xbefund.ui.MainWindow;
import de.xbefund.update.UpdateCheck;

import javax.swing.JOptionPane;
import java.io.File;
import java.io.PrintStream;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Einstieg. Ohne Argumente oder mit Dateien startet die Oberfläche;
 * mit --cli als erstem Argument läuft die Prüfung in der Konsole.
 */
public final class Main {

    /** Starke Referenz, sonst verwirft der Garbage Collector den Logger samt Einstellung. */
    private static final Logger VERAPDF_LOG = Logger.getLogger("org.verapdf");

    public static void main(String[] args) throws Exception {
        VERAPDF_LOG.setLevel(Level.SEVERE);
        // Für die Update-Abfrage: den in Windows eingestellten Proxy verwenden. Muss vor der ersten
        // Netzwerknutzung gesetzt sein; die lokale Verbindung zum KoSIT-Dienst umgeht den Proxy ausdrücklich.
        System.setProperty("java.net.useSystemProxies", System.getProperty("java.net.useSystemProxies", "true"));
        AppPaths paths = AppPaths.fromSystem();
        String problem = paths.checkInstallation();
        boolean cli = args.length > 0 && args[0].equals("--cli");

        if (args.length > 0 && args[0].equals("--versions")) {
            AppInfo.Versions v = AppInfo.detect(paths);
            PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            out.println("app=" + v.app());
            out.println("mustang=" + v.mustang());
            out.println("kosit=" + v.kosit());
            out.println("config=" + v.config());
            out.println("en16931Schematron=" + v.en16931Schematron());
            out.println("xrechnungSchematron=" + v.xrechnungSchematron());
            return;
        }

        if (args.length > 0 && args[0].equals("--updates")) {
            System.exit(runUpdates(paths, AppInfo.detect(paths)));
        }

        if (args.length > 0 && args[0].equals("--pdf")) {
            System.exit(runPdf(Arrays.copyOfRange(args, 1, args.length), AppInfo.detect(paths)));
        }

        if (cli) {
            runCli(paths, problem, Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (problem != null) {
            JOptionPane.showMessageDialog(null, problem, AppInfo.NAME, JOptionPane.ERROR_MESSAGE);
            System.exit(2);
        }
        MainWindow.start(paths, Arrays.stream(args).map(File::new).toList());
    }

    /** --updates: fragt die neuesten Versionen ab und gibt sie aus. Exit 0 aktuell, 1 Update verfügbar, 2 Abfrage gescheitert. */
    private static int runUpdates(AppPaths paths, AppInfo.Versions versions) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        var items = UpdateCheck.run(versions, paths, versions.app());
        boolean update = false;
        boolean failed = false;
        for (UpdateCheck.Item i : items) {
            out.printf("%-22s eingesetzt %-12s neueste %-12s %s%s%n", i.name(), i.installed(),
                    i.latest().isEmpty() ? "-" : i.latest(), i.status().label(),
                    i.note().isEmpty() ? "" : "  (" + i.note() + ")");
            update |= i.status() == UpdateCheck.Status.UPDATE;
            failed |= i.status() == UpdateCheck.Status.FAILED;
        }
        return failed ? 2 : update ? 1 : 0;
    }

    /** --pdf eingabe.(xml|pdf) ausgabe.pdf: schreibt die Rechnungsvorschau als PDF, ohne Oberfläche. */
    private static int runPdf(String[] args, AppInfo.Versions versions) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        if (args.length != 2) {
            out.println("Aufruf: XBefund --pdf <rechnung.xml|rechnung.pdf> <vorschau.pdf>");
            return 2;
        }
        try {
            Path in = Paths.get(args[0]);
            InvoiceView view = InvoiceParser.parse(InvoiceSource.xmlBytes(in));
            PreviewPdf.write(view, in.getFileName().toString(), AppInfo.NAME + " " + versions.app(), Paths.get(args[1]));
            out.println("PDF geschrieben: " + args[1] + " (" + Files.size(Paths.get(args[1])) + " Bytes)");
            out.println(AppInfo.DISCLAIMER);
            return 0;
        } catch (Exception e) {
            out.println("Fehler: " + e.getMessage());
            return 1;
        }
    }

    private static void runCli(AppPaths paths, String problem, String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        if (args.length == 0) {
            out.println("Aufruf: XBefund --cli <rechnung.pdf|rechnung.xml> ...");
            System.exit(2);
        }
        if (problem != null) {
            out.println(problem);
            System.exit(2);
        }

        out.println(AppInfo.NAME + " · " + AppInfo.detect(paths).summary());
        InvoiceValidator validator = new InvoiceValidator(paths);
        int invalid = 0;
        for (String arg : args) {
            Path file = Paths.get(arg);
            if (!Files.isRegularFile(file)) {
                out.println("Datei nicht gefunden: " + arg);
                invalid++;
                continue;
            }
            ValidationResult r;
            try {
                r = validator.validate(file);
            } catch (java.io.IOException e) {
                out.println("Fehler bei " + arg + ": " + e.getMessage());
                invalid++;
                continue;
            }
            print(out, r);
            if (!r.valid()) {
                invalid++;
            }
        }
        out.printf("%n%s%n", AppInfo.DISCLAIMER);
        System.exit(invalid == 0 ? 0 : 1);
    }

    private static void print(PrintStream out, ValidationResult r) {
        out.printf("%n=== %s%n", r.file().getFileName());
        out.printf("Format: %s   Profil: %s   Ergebnis: %s%n", r.format(), r.profile().isBlank() ? "-" : r.profile(),
                r.valid() ? "GÜLTIG" : "UNGÜLTIG");
        out.printf("  Mustang: %s   KoSIT: %s%n", r.mustang().label(), r.kosit().label());
        out.printf("Fehler: %d  Warnungen: %d   Hinweise: %d%n",
                r.count(Severity.ERROR) + r.count(Severity.FATAL), r.count(Severity.WARNING), r.count(Severity.INFO));
        for (Finding f : r.findings()) {
            out.printf("  [%-7s] %-6s %-22s %s%n", f.severity(), f.source().label(), f.ruleId(), f.message());
            if (!f.location().isBlank()) {
                out.printf("             %s%n", f.location());
            }
        }
    }
}
