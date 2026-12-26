package de.xbefund.preview;

import de.xbefund.AppInfo;
import de.xbefund.preview.InvoiceView.Block;
import de.xbefund.preview.InvoiceView.Column;
import de.xbefund.preview.InvoiceView.Field;
import de.xbefund.preview.InvoiceView.FieldBlock;
import de.xbefund.preview.InvoiceView.Row;
import de.xbefund.preview.InvoiceView.TableBlock;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.Fop;
import org.apache.fop.apps.FopConfParser;
import org.apache.fop.apps.FopFactory;
import org.apache.xmlgraphics.util.MimeConstants;

import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Schreibt die Vorschau als PDF (A4) mit Apache FOP. */
public final class PreviewPdf {

    private static final String INK = "#222222";
    private static final String GRAY = "#7a7a7a";
    private static final String RED = "#c62828";
    private static final String HEAD = "#1a3a5c";
    private static final String HEAD_BG = "#e6ecf2";

    /** Starke Referenz, sonst verwirft der Garbage Collector die Einstellung wieder. */
    private static final Logger FOP_LOG = Logger.getLogger("org.apache.fop");

    private PreviewPdf() {
    }

    /**
     * @param fileName  Name der geprüften Datei (Anzeige im Kopf)
     * @param appInfo   z. B. "XBefund 0.1.0" (Anzeige im Fuß)
     */
    public static void write(InvoiceView view, String fileName, String appInfo, Path target) throws IOException {
        render(buildFo(view, fileName, appInfo), "Rechnung " + view.number(), appInfo, target);
    }

    /** Setzt ein XSL-FO-Dokument als PDF; bei Fehlern bleibt keine unvollständige Datei zurück. */
    public static void render(String fo, String title, String appInfo, Path target) throws IOException {
        FOP_LOG.setLevel(Level.SEVERE);
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(target))) {
            FopFactory factory = new FopConfParser(new ByteArrayInputStream(fopConfig().getBytes(StandardCharsets.UTF_8)),
                    new File(".").toURI()).getFopFactoryBuilder().build();
            FOUserAgent agent = factory.newFOUserAgent();
            agent.setTitle(title);
            agent.setCreator(appInfo);
            Fop fop = factory.newFop(MimeConstants.MIME_PDF, agent, out);
            // Die JDK-Implementierung: Saxon (von Mustang) ist hier nicht nötig
            Transformer t = identityTransformer();
            t.transform(new StreamSource(new StringReader(fo)), new SAXResult(fop.getDefaultHandler()));
        } catch (Exception e) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // unvollständige Datei bleibt, wenn sie sich nicht löschen lässt
            }
            throw new IOException("PDF konnte nicht erzeugt werden: " + e.getMessage(), e);
        }
    }

    private static Transformer identityTransformer() throws Exception {
        TransformerFactory f;
        try {
            f = TransformerFactory.newInstance("com.sun.org.apache.xalan.internal.xsltc.trax.TransformerFactoryImpl", null);
        } catch (Exception | LinkageError e) {
            f = TransformerFactory.newInstance();
        }
        return f.newTransformer();
    }

    /** Feste, OFL-lizenzierte Noto-Sans-Dateien aus dem JAR; keine Systemfonts oder Font-Caches. */
    static String fopConfig() {
        return "<fop version=\"1.0\"><use-cache>false</use-cache>"
                + "<renderers><renderer mime=\"application/pdf\"><fonts>"
                + fontConfig("NotoSans-Regular.ttf", "normal")
                + fontConfig("NotoSans-Bold.ttf", "bold")
                + "</fonts></renderer></renderers></fop>";
    }

    private static String fontConfig(String filename, String weight) {
        var resource = java.util.Objects.requireNonNull(PreviewPdf.class.getResource("/fonts/" + filename),
                "Mitgelieferte PDF-Schrift fehlt: " + filename);
        String url = resource.toExternalForm().replace("&", "&amp;").replace("\"", "&quot;");
        return "<font embed-url=\"" + url + "\" embedding-mode=\"subset\">"
                + "<font-triplet name=\"Noto Sans\" style=\"normal\" weight=\"" + weight + "\"/></font>";
    }

    // ------------------------------------------------------------------ XSL-FO

    static String buildFo(InvoiceView view, String fileName, String appInfo) {
        StringBuilder sb = new StringBuilder(32768);
        openDocument(sb, "Rechnung " + view.number() + " · " + fileName,
                "Datenvorschau aus dem Rechnungs-XML, kein Original-Rechnungsdokument.", appInfo);

        sb.append("<fo:block font-size=\"16pt\" font-weight=\"bold\" color=\"").append(HEAD).append("\">Rechnung ")
                .append(esc(view.number().isEmpty() ? "(ohne Nummer)" : view.number())).append("</fo:block>");
        List<String> meta = new ArrayList<>();
        if (!view.kind().isEmpty()) {
            meta.add(view.kind());
        }
        meta.add("Format " + view.syntax());
        if (!view.currency().isEmpty()) {
            meta.add("Währung " + view.currency());
        }
        sb.append("<fo:block color=\"#555555\" space-after=\"1pt\">").append(esc(String.join(" · ", meta))).append("</fo:block>");
        sb.append("<fo:block font-size=\"7.5pt\" color=\"").append(GRAY)
                .append("\">Die grauen Nummern sind die Geschäftsbegriffe (BT) und Gruppen (BG) der EN 16931.</fo:block>");

        List<String> missing = view.missingMandatory();
        if (!missing.isEmpty()) {
            sb.append("<fo:block color=\"").append(RED).append("\" font-weight=\"bold\" space-before=\"6pt\" ")
                    .append("border=\"0.6pt solid ").append(RED).append("\" padding=\"4pt\">Pflichtangaben fehlen (")
                    .append(missing.size()).append("): ").append(esc(String.join(", ", missing))).append("</fo:block>");
        }

        for (Block block : view.blocks()) {
            heading(sb, block);
            if (block instanceof FieldBlock fb) {
                fields(sb, fb);
            } else if (block instanceof TableBlock tb) {
                table(sb, tb);
            }
        }

        closeDocument(sb);
        return sb.toString();
    }

    /** A4-Seite mit Kopfzeile sowie Fußzeile aus Hinweis, Erstellung, Haftungshinweis und Seitenzahl; danach folgt der Inhalt. */
    public static void openDocument(StringBuilder sb, String header, String note, String appInfo) {
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<fo:root xmlns:fo=\"http://www.w3.org/1999/XSL/Format\" font-family=\"Noto Sans\" font-size=\"9pt\" color=\"")
                .append(INK).append("\">")
                .append("<fo:layout-master-set><fo:simple-page-master master-name=\"A4\" page-width=\"210mm\" page-height=\"297mm\" ")
                .append("margin-top=\"10mm\" margin-bottom=\"8mm\" margin-left=\"15mm\" margin-right=\"15mm\">")
                .append("<fo:region-body margin-top=\"12mm\" margin-bottom=\"14mm\"/>")
                .append("<fo:region-before extent=\"10mm\"/><fo:region-after extent=\"12mm\"/>")
                .append("</fo:simple-page-master></fo:layout-master-set>")
                .append("<fo:page-sequence master-reference=\"A4\">");

        // Kopf auf jeder Seite
        sb.append("<fo:static-content flow-name=\"xsl-region-before\"><fo:block font-size=\"8pt\" color=\"").append(GRAY)
                .append("\" border-bottom=\"0.5pt solid #cccccc\" padding-bottom=\"2pt\">")
                .append(esc(header))
                .append("</fo:block></fo:static-content>");

        // Fuß: Hinweis, Erstellung, Seitenzahl
        sb.append("<fo:static-content flow-name=\"xsl-region-after\"><fo:block font-size=\"7.5pt\" color=\"").append(GRAY)
                .append("\" border-top=\"0.5pt solid #cccccc\" padding-top=\"2pt\">")
                .append("<fo:block text-align=\"end\">Seite <fo:page-number/> von <fo:page-number-citation ref-id=\"ende\"/></fo:block>")
                .append("<fo:block>").append(esc(note)).append(" Erstellt am ")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))
                .append(" mit ").append(esc(appInfo)).append("</fo:block>")
                .append("<fo:block>").append(esc(AppInfo.DISCLAIMER)).append("</fo:block>")
                .append("</fo:block></fo:static-content>");

        sb.append("<fo:flow flow-name=\"xsl-region-body\">");
    }

    public static void closeDocument(StringBuilder sb) {
        sb.append("<fo:block id=\"ende\"/></fo:flow></fo:page-sequence></fo:root>");
    }

    private static void heading(StringBuilder sb, Block block) {
        sb.append("<fo:block font-size=\"10.5pt\" font-weight=\"bold\" color=\"").append(HEAD)
                .append("\" space-before=\"10pt\" space-after=\"2pt\" keep-with-next.within-page=\"always\" ")
                .append("border-bottom=\"0.6pt solid ").append(HEAD).append("\">").append(esc(block.title()));
        if (!block.bg().isEmpty()) {
            sb.append("  <fo:inline font-size=\"7.5pt\" font-weight=\"normal\" color=\"").append(GRAY).append("\">")
                    .append(esc(block.bg())).append("</fo:inline>");
        }
        sb.append("</fo:block>");
    }

    private static void fields(StringBuilder sb, FieldBlock fb) {
        sb.append("<fo:table table-layout=\"fixed\" width=\"100%\" space-before=\"2pt\" keep-together.within-page=\"always\">")
                .append("<fo:table-column column-width=\"15mm\"/><fo:table-column column-width=\"52mm\"/>")
                .append("<fo:table-column column-width=\"proportional-column-width(1)\"/><fo:table-body>");
        for (Field f : fb.fields()) {
            sb.append("<fo:table-row keep-together.within-page=\"always\">")
                    .append(cell(f.bt(), "font-size=\"7.5pt\" color=\"" + GRAY + "\""))
                    .append(cell(f.label(), "color=\"#555555\""));
            if (f.hasValue()) {
                sb.append(cell(f.value(), ""));
            } else if (f.missing()) {
                sb.append(cell("fehlt", "color=\"" + RED + "\" font-weight=\"bold\""));
            } else {
                sb.append(cell("nicht angegeben", "color=\"" + GRAY + "\""));
            }
            sb.append("</fo:table-row>");
        }
        sb.append("</fo:table-body></fo:table>");
    }

    private static void table(StringBuilder sb, TableBlock tb) {
        sb.append("<fo:table table-layout=\"fixed\" width=\"100%\" space-before=\"2pt\">");
        for (Column c : tb.columns()) {
            sb.append("<fo:table-column column-width=\"").append(width(c)).append("\"/>");
        }
        sb.append("<fo:table-header>");
        sb.append("<fo:table-row background-color=\"").append(HEAD_BG).append("\">");
        for (Column c : tb.columns()) {
            sb.append("<fo:table-cell padding=\"2pt\"><fo:block font-weight=\"bold\" text-align=\"")
                    .append(c.right() ? "end" : "start").append("\">").append(esc(c.label()))
                    .append("</fo:block><fo:block font-size=\"7pt\" font-weight=\"normal\" color=\"").append(GRAY)
                    .append("\" text-align=\"").append(c.right() ? "end" : "start").append("\">").append(esc(c.bt()))
                    .append("</fo:block></fo:table-cell>");
        }
        sb.append("</fo:table-row></fo:table-header><fo:table-body>");
        for (Row row : tb.rows()) {
            sb.append("<fo:table-row keep-together.within-page=\"always\">");
            for (int i = 0; i < tb.columns().size(); i++) {
                String v = row.cells().get(i);
                boolean right = tb.columns().get(i).right();
                if (v.isEmpty() && row.missing().contains(i)) {
                    sb.append(cell("fehlt", "color=\"" + RED + "\" font-weight=\"bold\" text-align=\"" + (right ? "end" : "start") + "\"",
                            "0.4pt solid #dddddd"));
                } else {
                    sb.append(cell(v, "text-align=\"" + (right ? "end" : "start") + "\"",
                            row.details().isEmpty() ? "0.4pt solid #dddddd" : null));
                }
            }
            sb.append("</fo:table-row>");
            if (!row.details().isEmpty()) {
                sb.append("<fo:table-row keep-with-previous.within-page=\"always\"><fo:table-cell><fo:block/></fo:table-cell>")
                        .append("<fo:table-cell number-columns-spanned=\"").append(Math.max(1, tb.columns().size() - 1))
                        .append("\" padding=\"0pt 2pt 3pt 2pt\" border-bottom=\"0.4pt solid #dddddd\">");
                for (Field d : row.details()) {
                    sb.append("<fo:block font-size=\"7.5pt\" color=\"#555555\" linefeed-treatment=\"preserve\">")
                            .append("<fo:inline color=\"").append(GRAY).append("\">").append(esc(d.bt())).append("</fo:inline> ")
                            .append(esc(d.label())).append(": ");
                    if (d.missing()) {
                        sb.append("<fo:inline color=\"").append(RED).append("\" font-weight=\"bold\">fehlt</fo:inline>");
                    } else {
                        sb.append(esc(d.value()));
                    }
                    sb.append("</fo:block>");
                }
                sb.append("</fo:table-cell></fo:table-row>");
            }
        }
        sb.append("</fo:table-body></fo:table>");
    }

    /** Feste Breite für kurze oder numerische Spalten, der Rest teilt sich den Platz. */
    private static String width(Column c) {
        if (c.right()) {
            return c.label().length() <= 8 ? "20mm" : "27mm";
        }
        return switch (c.label()) {
            case "Pos.", "Einheit", "Code" -> "14mm";
            default -> "proportional-column-width(1)";
        };
    }

    private static String cell(String text, String blockAttributes) {
        return cell(text, blockAttributes, null);
    }

    private static String cell(String text, String blockAttributes, String borderBottom) {
        return "<fo:table-cell padding=\"1.5pt 2pt\""
                + (borderBottom == null ? "" : " border-bottom=\"" + borderBottom + "\"") + ">"
                + "<fo:block linefeed-treatment=\"preserve\" " + blockAttributes + ">" + esc(text) + "</fo:block></fo:table-cell>";
    }

    /**
     * Schützt XML-Zeichen, entfernt Steuerzeichen und setzt in sehr langen Wörtern (IBAN-Listen,
     * URLs) Umbruchstellen, weil FOP Wörter sonst nicht trennt und über den Rand schreibt.
     */
    public static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        int run = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 && c != '\n') {
                continue;
            }
            run = Character.isWhitespace(c) ? 0 : run + 1;
            if (run > 28) {
                sb.append('\u200B');
                run = 0;
            }
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
