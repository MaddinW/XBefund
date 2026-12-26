package de.xbefund.report;

import de.xbefund.AppInfo;
import de.xbefund.model.Finding;
import de.xbefund.model.Severity;
import de.xbefund.model.ValidationResult;
import de.xbefund.model.Verdict;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Erzeugt einen eigenständigen HTML-Prüfbericht (eine Datei, ohne externe Ressourcen). */
public final class HtmlReport {

    private HtmlReport() {
    }

    public static String build(ValidationResult r, AppInfo.Versions versions) {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("<!DOCTYPE html>\n<html lang=\"de\"><head><meta charset=\"UTF-8\">\n")
                .append("<title>Prüfbericht ").append(esc(r.file().getFileName().toString())).append("</title>\n")
                .append("<style>\n")
                .append("body{font:14px/1.45 Segoe UI,Arial,sans-serif;margin:2rem auto;max-width:1100px;padding:0 1rem;color:#222}\n")
                .append("h1{font-size:1.4rem;margin:0 0 .3rem}.meta{color:#555;margin:.1rem 0}\n")
                .append(".badge{display:inline-block;padding:.15rem .6rem;border-radius:4px;color:#fff;font-weight:600;margin-right:.4rem}\n")
                .append(".VALID{background:#2e7d32}.INVALID{background:#c62828}.NOT_APPLICABLE{background:#757575}\n")
                .append("table{border-collapse:collapse;width:100%;margin-top:1rem}th,td{border:1px solid #ddd;padding:.35rem .5rem;vertical-align:top;text-align:left}\n")
                .append("th{background:#f2f2f2}.loc{color:#666;font:12px Consolas,monospace;word-break:break-all}\n")
                .append(".ERROR td:first-child,.FATAL td:first-child{color:#c62828;font-weight:600}.WARNING td:first-child{color:#b26a00;font-weight:600}.INFO td:first-child{color:#1565c0}\n")
                .append("h2{font-size:1.1rem;margin:1.6rem 0 0}\n")
                .append("table.env{width:auto;margin-top:.5rem}table.env th{font-weight:600;white-space:nowrap}table.env td{word-break:break-all}\n")
                .append("footer{margin-top:2rem;color:#777;font-size:12px}\n")
                .append("@media print{body{margin:0}}\n")
                .append("</style></head><body>\n");

        sb.append("<h1>Prüfbericht: ").append(esc(r.file().getFileName().toString())).append("</h1>\n");
        sb.append("<p class=\"meta\">Format: ").append(esc(r.format())).append("</p>\n");
        if (!r.profile().isBlank()) {
            sb.append("<p class=\"meta\">Profil: ").append(esc(r.profile())).append("</p>\n");
        }
        sb.append("<p>").append(badge("Gesamt", r.valid() ? Verdict.VALID : Verdict.INVALID))
                .append(badge("Mustang", r.mustang()))
                .append(badge("KoSIT", r.kosit())).append("</p>\n");
        sb.append("<p class=\"meta\">Fehler: ").append(r.count(Severity.ERROR) + r.count(Severity.FATAL))
                .append(" · Warnungen: ").append(r.count(Severity.WARNING))
                .append(" · Hinweise: ").append(r.count(Severity.INFO)).append("</p>\n");

        sb.append("<h2>Prüfumgebung</h2>\n<table class=\"env\">\n");
        row(sb, "Geprüft am", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));
        row(sb, "Datei", r.file().toAbsolutePath().toString());
        row(sb, "Programm", AppInfo.NAME + " " + versions.app());
        row(sb, "Mustang", versions.mustang());
        row(sb, "KoSIT Validator", versions.kosit());
        row(sb, "Prüfkonfiguration", versions.config());
        row(sb, "Regeln EN 16931", versions.en16931Schematron());
        row(sb, "Regeln XRechnung", versions.xrechnungSchematron());
        sb.append("</table>\n<h2>Befunde</h2>\n");

        if (r.findings().isEmpty()) {
            sb.append("<p>Keine Befunde.</p>\n");
        } else {
            sb.append("<table><tr><th>Schwere</th><th>Prüfer</th><th>Regel</th><th>Meldung</th></tr>\n");
            for (Finding f : r.findings()) {
                sb.append("<tr class=\"").append(f.severity()).append("\"><td>").append(label(f.severity()))
                        .append("</td><td>").append(esc(f.source().label()))
                        .append(f.area().isBlank() ? "" : " (" + esc(f.area()) + ")")
                        .append("</td><td>").append(esc(f.ruleId()))
                        .append("</td><td>").append(esc(f.message()));
                if (!f.location().isBlank()) {
                    sb.append("<div class=\"loc\">").append(esc(f.location())).append("</div>");
                }
                sb.append("</td></tr>\n");
            }
            sb.append("</table>\n");
        }

        sb.append("<footer><p>").append(esc(AppInfo.DISCLAIMER)).append("</p>\nErstellt mit ").append(AppInfo.NAME).append(' ').append(esc(versions.app()))
                .append(" · ").append(esc(versions.summary())).append("</footer>\n</body></html>\n");
        return sb.toString();
    }

    private static void row(StringBuilder sb, String label, String value) {
        sb.append("<tr><th>").append(esc(label)).append("</th><td>").append(esc(value)).append("</td></tr>\n");
    }

    private static String badge(String name, Verdict v) {
        return "<span class=\"badge " + v.name() + "\">" + name + ": " + esc(v.label()) + "</span>";
    }

    public static String label(Severity s) {
        return switch (s) {
            case INFO -> "Hinweis";
            case WARNING -> "Warnung";
            case ERROR -> "Fehler";
            case FATAL -> "Schwerer Fehler";
        };
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
