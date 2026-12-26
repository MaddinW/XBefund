package de.xbefund.ui;

import javax.swing.filechooser.FileNameExtensionFilter;
import java.io.File;
import java.util.Locale;

/** Dateitypen des Prüfberichts im Speichern-Dialog. */
enum ReportFormat {
    PDF("PDF-Dokument (*.pdf)", "pdf"),
    HTML("HTML-Datei (*.html)", "html", "htm");

    private final String description;
    private final String[] extensions;

    ReportFormat(String description, String... extensions) {
        this.description = description;
        this.extensions = extensions;
    }

    FileNameExtensionFilter filter() {
        return new FileNameExtensionFilter(description, extensions);
    }

    /** Dateityp laut Endung oder null, wenn keine passt. */
    static ReportFormat of(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (ReportFormat f : values()) {
            for (String e : f.extensions) {
                if (lower.endsWith("." + e)) {
                    return f;
                }
            }
        }
        return null;
    }

    /** Eine eingegebene Endung .pdf/.html gilt; ohne sie wird die des gewählten Dateityps angehängt. */
    File complete(File file) {
        return of(file.getName()) != null ? file : new File(file.getParentFile(), file.getName() + "." + extensions[0]);
    }

    /** Dateiname nach einem Wechsel des Dateityps: bekannte Endung austauschen, sonst anhängen. */
    String rename(String name) {
        if (of(name) == this) {
            return name;
        }
        String base = of(name) == null ? name : name.substring(0, name.lastIndexOf('.'));
        return base + "." + extensions[0];
    }
}
