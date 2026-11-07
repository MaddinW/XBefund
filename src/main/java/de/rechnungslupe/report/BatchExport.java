package de.rechnungslupe.report;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.model.ValidationResult;
import de.rechnungslupe.preview.InvoiceView;
import de.rechnungslupe.preview.PreviewPdf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Gibt vorhandene Prüfergebnisse aus; führt keine erneute Validierung durch. */
public final class BatchExport {
    public record Item(Path file, ValidationResult result, InvoiceView preview,
                       String validationError, String previewError) { }
    public record Failure(String file, String reason) { }
    public record Summary(int selected, int successful, List<Failure> failures, List<Path> files) {
        public Summary {
            failures = List.copyOf(failures);
            files = List.copyOf(files);
        }
        public int failed() { return failures.size(); }
        public String message() {
            StringBuilder text = new StringBuilder("Ausgewählte Rechnungen: " + selected
                    + "\nErfolgreich (Bericht und Vorschau): " + successful
                    + "\nFehlgeschlagen / unvollständig: " + failed()
                    + "\nErzeugte Dateien: " + files.size());
            if (!failures.isEmpty()) {
                text.append("\n\nFehler (bereits erzeugte Dateien bleiben erhalten):\n");
                for (Failure failure : failures) text.append("\n").append(failure.file()).append(": ").append(failure.reason());
            }
            return text.toString();
        }
    }

    private BatchExport() { }

    public static Summary write(List<Item> items, Path directory, AppInfo.Versions versions,
                                Consumer<String> progress) throws IOException {
        items = List.copyOf(items);
        if (!Files.isDirectory(directory)) throw new IOException("Der Zielordner ist nicht verfügbar: " + directory);
        Set<String> used = new HashSet<>();
        try (var paths = Files.list(directory)) {
            paths.forEach(p -> used.add(key(p.getFileName().toString())));
        }
        var failures = new ArrayList<Failure>();
        var files = new ArrayList<Path>();
        int successful = 0;
        for (Item item : items) {
            String name = item.file().getFileName().toString();
            var errors = new ArrayList<String>();
            if (item.result() == null) {
                errors.add("Kein Prüfergebnis: " + reason(item.validationError(), "Prüfung nicht abgeschlossen"));
            } else {
                String base = safeBase(name);
                writeOne(directory, base + "_Pruefbericht", ".html", used, files, errors, "Prüfbericht",
                        p -> Files.writeString(p, HtmlReport.build(item.result(), versions), StandardCharsets.UTF_8));
                if (item.preview() == null) {
                    errors.add("Keine Rechnungsvorschau: " + reason(item.previewError(), "kein lesbares Rechnungs-XML"));
                } else {
                    writeOne(directory, base + "_Vorschau", ".pdf", used, files, errors, "Rechnungsvorschau",
                            p -> PreviewPdf.write(item.preview(), name, AppInfo.NAME + " " + versions.app(), p));
                }
            }
            if (errors.isEmpty()) successful++;
            else failures.add(new Failure(name, String.join("; ", errors)));
            progress.accept("Sammelausgabe: " + (successful + failures.size()) + "/" + items.size() + " · " + name);
        }
        return new Summary(items.size(), successful, failures, files);
    }

    @FunctionalInterface
    private interface Writer { void write(Path file) throws IOException; }

    private static void writeOne(Path directory, String stem, String extension, Set<String> used,
                                 List<Path> files, List<String> errors, String label, Writer writer) {
        Path target = null;
        Path temporary = null;
        try {
            // Generatoren dürfen ihre eigene fehlerhafte Datei entfernen. Deshalb zunächst
            // isoliert schreiben, damit die Bereinigung keinen fremden reservierten Namen trifft.
            temporary = Files.createTempFile(directory, ".rechnungslupe-ausgabe-", ".tmp");
            writer.write(temporary);
            target = reserve(directory, stem, extension, used);
            try (var in = Files.newInputStream(temporary);
                 var out = Files.newOutputStream(target, java.nio.file.StandardOpenOption.WRITE,
                         java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                in.transferTo(out);
            }
            files.add(target);
        } catch (IOException | RuntimeException e) {
            errors.add(label + ": " + reason(e.getMessage(), e.getClass().getSimpleName()));
            if (target != null) {
                try {
                    Files.deleteIfExists(target);
                } catch (IOException | RuntimeException cleanup) {
                    errors.add("Unvollständige Datei konnte nicht entfernt werden: " + target.getFileName());
                }
            }
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException | RuntimeException cleanup) {
                    errors.add("Temporäre Ausgabedatei konnte nicht entfernt werden: " + temporary.getFileName());
                }
            }
        }
    }

    /** CREATE_NEW reserviert den Namen auch gegen parallel laufende Ausgaben. */
    private static Path reserve(Path directory, String stem, String extension, Set<String> used) throws IOException {
        for (int n = 1; n < Integer.MAX_VALUE; n++) {
            String name = stem + (n == 1 ? "" : "_" + n) + extension;
            if (used.contains(key(name))) continue;
            Path target = directory.resolve(name);
            try {
                Files.createFile(target);
                used.add(key(name));
                return target;
            } catch (FileAlreadyExistsException e) {
                used.add(key(name));
            }
        }
        throw new IOException("Kein freier Dateiname gefunden");
    }

    static String safeBase(String original) {
        int dot = original.lastIndexOf('.');
        String base = dot > 0 ? original.substring(0, dot) : original;
        base = Normalizer.normalize(base, Normalizer.Form.NFC)
                .replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]", "_")
                .strip().replaceAll("^[. ]+|[. ]+$", "");
        if (base.isEmpty()) base = "Rechnung";
        if (base.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³]|CONIN\\$|CONOUT\\$)(\\..*)?")) base = "_" + base;
        // UTF-8-Bytes begrenzen, ohne Unicode-Zeichen zu zerschneiden; Platz für Suffix/Zähler lassen.
        StringBuilder limited = new StringBuilder();
        int bytes = 0;
        for (int cp : base.codePoints().toArray()) {
            String character = new String(Character.toChars(cp));
            bytes += character.getBytes(StandardCharsets.UTF_8).length;
            if (bytes > 120) break;
            limited.append(character);
        }
        return limited.toString().replaceAll("[. ]+$", "");
    }

    private static String key(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
    private static String reason(String text, String fallback) {
        return text == null || text.isBlank() ? fallback : text.replaceAll("[\\r\\n]+", " ");
    }
}
