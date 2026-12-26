package de.xbefund.report;

import de.xbefund.AppInfo;
import de.xbefund.model.Finding;
import de.xbefund.model.Severity;
import de.xbefund.model.ValidationResult;
import de.xbefund.model.Verdict;
import de.xbefund.preview.PreviewPdf;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static de.xbefund.preview.PreviewPdf.esc;

/** Prüfbericht als PDF (A4) mit demselben Inhalt wie {@link HtmlReport}. */
public final class PdfReport {

    private static final String BORDER = "0.4pt solid #dddddd";

    private PdfReport() {
    }

    public static void write(ValidationResult r, AppInfo.Versions versions, Path target) throws IOException {
        PreviewPdf.render(buildFo(r, versions), "Prüfbericht " + r.file().getFileName(),
                AppInfo.NAME + " " + versions.app(), target);
    }

    static String buildFo(ValidationResult r, AppInfo.Versions versions) {
        String name = r.file().getFileName().toString();
        StringBuilder sb = new StringBuilder(32768);
        PreviewPdf.openDocument(sb, "Prüfbericht · " + name, "Technischer Prüfbericht.", AppInfo.NAME + " " + versions.app());

        sb.append("<fo:block font-size=\"16pt\" font-weight=\"bold\" color=\"#1a3a5c\">Prüfbericht: ").append(esc(name))
                .append("</fo:block>");
        meta(sb, "Format: " + r.format());
        if (!r.profile().isBlank()) {
            meta(sb, "Profil: " + r.profile());
        }
        sb.append("<fo:block space-before=\"6pt\" space-after=\"4pt\" line-height=\"16pt\">");
        badge(sb, "Gesamt", r.valid() ? Verdict.VALID : Verdict.INVALID);
        badge(sb, "Mustang", r.mustang());
        badge(sb, "KoSIT", r.kosit());
        sb.append("</fo:block>");
        meta(sb, "Fehler: " + (r.count(Severity.ERROR) + r.count(Severity.FATAL)) + " · Warnungen: "
                + r.count(Severity.WARNING) + " · Hinweise: " + r.count(Severity.INFO));

        heading(sb, "Prüfumgebung");
        sb.append("<fo:table table-layout=\"fixed\" width=\"100%\"><fo:table-column column-width=\"38mm\"/>")
                .append("<fo:table-column column-width=\"proportional-column-width(1)\"/><fo:table-body>");
        row(sb, "Geprüft am", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));
        row(sb, "Datei", r.file().toAbsolutePath().toString());
        row(sb, "Programm", AppInfo.NAME + " " + versions.app());
        row(sb, "Mustang", versions.mustang());
        row(sb, "KoSIT Validator", versions.kosit());
        row(sb, "Prüfkonfiguration", versions.config());
        row(sb, "Regeln EN 16931", versions.en16931Schematron());
        row(sb, "Regeln XRechnung", versions.xrechnungSchematron());
        sb.append("</fo:table-body></fo:table>");

        heading(sb, "Befunde");
        if (r.findings().isEmpty()) {
            sb.append("<fo:block>Keine Befunde.</fo:block>");
        } else {
            findings(sb, r);
        }
        PreviewPdf.closeDocument(sb);
        return sb.toString();
    }

    private static void findings(StringBuilder sb, ValidationResult r) {
        sb.append("<fo:table table-layout=\"fixed\" width=\"100%\" font-size=\"8pt\">")
                .append("<fo:table-column column-width=\"19mm\"/><fo:table-column column-width=\"27mm\"/>")
                .append("<fo:table-column column-width=\"38mm\"/><fo:table-column column-width=\"proportional-column-width(1)\"/>")
                .append("<fo:table-header><fo:table-row background-color=\"#e6ecf2\" font-weight=\"bold\">");
        for (String label : new String[]{"Schwere", "Prüfer", "Regel", "Meldung"}) {
            cell(sb, label, "");
        }
        sb.append("</fo:table-row></fo:table-header><fo:table-body>");
        for (Finding f : r.findings()) {
            // Zahl statt "always": Ein Befund, der länger als eine Seite ist, muss umbrechen dürfen
            sb.append("<fo:table-row keep-together.within-page=\"5\">");
            cell(sb, HtmlReport.label(f.severity()), "font-weight=\"bold\" color=\"" + color(f.severity()) + "\"");
            cell(sb, f.source().label() + (f.area().isBlank() ? "" : " (" + f.area() + ")"), "");
            cell(sb, f.ruleId(), "");
            sb.append("<fo:table-cell padding=\"2pt\" border-bottom=\"").append(BORDER).append("\"><fo:block>")
                    .append(esc(f.message())).append("</fo:block>");
            if (!f.location().isBlank()) {
                sb.append("<fo:block font-size=\"7pt\" color=\"#666666\">").append(esc(f.location())).append("</fo:block>");
            }
            sb.append("</fo:table-cell></fo:table-row>");
        }
        sb.append("</fo:table-body></fo:table>");
    }

    private static void meta(StringBuilder sb, String text) {
        sb.append("<fo:block color=\"#555555\">").append(esc(text)).append("</fo:block>");
    }

    private static void heading(StringBuilder sb, String text) {
        sb.append("<fo:block font-size=\"10.5pt\" font-weight=\"bold\" color=\"#1a3a5c\" space-before=\"10pt\" space-after=\"3pt\" ")
                .append("keep-with-next.within-page=\"always\">").append(esc(text)).append("</fo:block>");
    }

    private static void row(StringBuilder sb, String label, String value) {
        sb.append("<fo:table-row>");
        cell(sb, label, "font-weight=\"bold\"");
        cell(sb, value, "");
        sb.append("</fo:table-row>");
    }

    private static void cell(StringBuilder sb, String text, String attributes) {
        sb.append("<fo:table-cell padding=\"2pt\" border-bottom=\"").append(BORDER).append("\"><fo:block ").append(attributes)
                .append(">").append(esc(text)).append("</fo:block></fo:table-cell>");
    }

    private static void badge(StringBuilder sb, String name, Verdict v) {
        String background = switch (v) {
            case VALID -> "#2e7d32";
            case INVALID -> "#c62828";
            case NOT_APPLICABLE -> "#757575";
        };
        sb.append("<fo:inline font-weight=\"bold\" color=\"#ffffff\" background-color=\"").append(background)
                .append("\" padding=\"2pt 5pt\">").append(name).append(": ").append(esc(v.label()))
                .append("</fo:inline><fo:leader leader-length=\"5mm\"/>");
    }

    private static String color(Severity s) {
        return switch (s) {
            case ERROR, FATAL -> "#c62828";
            case WARNING -> "#b26a00";
            case INFO -> "#1565c0";
        };
    }
}
