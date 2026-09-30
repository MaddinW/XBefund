package de.rechnungslupe;

import de.rechnungslupe.engine.InvoiceValidator;
import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.ValidationResult;
import de.rechnungslupe.ui.MainWindow;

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

    private static void runCli(AppPaths paths, String problem, String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        if (args.length == 0) {
            out.println("Aufruf: Rechnungslupe --cli <rechnung.pdf|rechnung.xml> ...");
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
            ValidationResult r = validator.validate(file);
            print(out, r);
            if (!r.valid()) {
                invalid++;
            }
        }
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
