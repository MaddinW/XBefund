package de.xbefund.preview;

import de.xbefund.AppInfo;
import de.xbefund.preview.InvoiceView.Block;
import de.xbefund.preview.InvoiceView.Column;
import de.xbefund.preview.InvoiceView.Field;
import de.xbefund.preview.InvoiceView.FieldBlock;
import de.xbefund.preview.InvoiceView.Row;
import de.xbefund.preview.InvoiceView.TableBlock;

import java.util.List;

/**
 * HTML für die Vorschau im Fenster. Bewusst einfaches HTML 3.2 mit wenigen CSS-Regeln, weil das
 * Swing-Textfeld nur diesen Umfang darstellt; die Regeln stehen in {@link #STYLESHEET}.
 */
public final class PreviewHtml {

    /** Regeln für den HTMLEditorKit des Vorschau-Fensters. */
    public static final String STYLESHEET = String.join("\n",
            "body { font-family: SansSerif; font-size: 12pt; color: #222222; margin: 10px; }",
            "h1 { font-size: 17pt; margin-top: 0px; margin-bottom: 2px; }",
            "h3 { font-size: 12pt; margin-top: 14px; margin-bottom: 3px; color: #1a3a5c; }",
            "td, th { font-size: 12pt; }",
            "th { background-color: #e6ecf2; text-align: left; }",
            ".bt { font-size: 9pt; color: #7a7a7a; }",
            ".sub { color: #555555; }",
            ".miss { color: #c62828; font-weight: bold; }",
            ".none { color: #8a8a8a; }",
            ".detail { font-size: 10pt; color: #555555; }");

    private PreviewHtml() {
    }

    public static String render(InvoiceView view, String fileName) {
        StringBuilder sb = new StringBuilder(16384);
        sb.append("<html><body>");

        sb.append("<h1>Rechnung ").append(esc(view.number().isEmpty() ? "(ohne Nummer)" : view.number())).append("</h1>");
        sb.append("<div class=\"sub\">");
        if (!view.kind().isEmpty()) {
            sb.append(esc(view.kind())).append(" &nbsp;·&nbsp; ");
        }
        sb.append("Format ").append(esc(view.syntax()));
        if (!view.currency().isEmpty()) {
            sb.append(" &nbsp;·&nbsp; Währung ").append(esc(view.currency()));
        }
        sb.append(" &nbsp;·&nbsp; ").append(esc(fileName)).append("</div>");
        sb.append("<div class=\"bt\">Die grauen Nummern sind die Geschäftsbegriffe (BT) und Gruppen (BG) der EN 16931.</div>");

        List<String> missing = view.missingMandatory();
        if (!missing.isEmpty()) {
            sb.append("<p class=\"miss\">Pflichtangaben fehlen (").append(missing.size()).append("): ")
                    .append(esc(String.join(", ", missing))).append("</p>");
        }

        for (Block block : view.blocks()) {
            sb.append("<h3>").append(esc(block.title()));
            if (!block.bg().isEmpty()) {
                sb.append(" &nbsp;<span class=\"bt\">").append(esc(block.bg())).append("</span>");
            }
            sb.append("</h3>");
            if (block instanceof FieldBlock fb) {
                fields(sb, fb);
            } else if (block instanceof TableBlock tb) {
                table(sb, tb);
            }
        }
        sb.append("<p class=\"bt\">").append(esc(AppInfo.DISCLAIMER)).append("</p>");
        sb.append("</body></html>");
        return sb.toString();
    }

    private static void fields(StringBuilder sb, FieldBlock fb) {
        sb.append("<table width=\"100%\" cellspacing=\"0\" cellpadding=\"3\" border=\"0\">");
        for (Field f : fb.fields()) {
            sb.append("<tr valign=\"top\"><td width=\"60\" class=\"bt\">").append(esc(f.bt()))
                    .append("</td><td width=\"230\" class=\"sub\">").append(esc(f.label()))
                    .append("</td><td>").append(value(f)).append("</td></tr>");
        }
        sb.append("</table>");
    }

    private static void table(StringBuilder sb, TableBlock tb) {
        int cols = tb.columns().size();
        sb.append("<table width=\"100%\" cellspacing=\"0\" cellpadding=\"3\" border=\"0\"><tr valign=\"bottom\">");
        for (Column c : tb.columns()) {
            sb.append("<th").append(c.right() ? " align=\"right\"" : "").append(">").append(esc(c.label()))
                    .append("<br><span class=\"bt\">").append(esc(c.bt())).append("</span></th>");
        }
        sb.append("</tr>");
        for (Row row : tb.rows()) {
            sb.append("<tr valign=\"top\">");
            for (int i = 0; i < cols; i++) {
                String cell = row.cells().get(i);
                sb.append("<td").append(tb.columns().get(i).right() ? " align=\"right\"" : "").append(">");
                if (cell.isEmpty()) {
                    sb.append(row.missing().contains(i) ? "<span class=\"miss\">fehlt</span>" : "");
                } else {
                    sb.append(multiline(cell));
                }
                sb.append("</td>");
            }
            sb.append("</tr>");
            if (!row.details().isEmpty()) {
                sb.append("<tr valign=\"top\"><td></td><td colspan=\"").append(Math.max(1, cols - 1)).append("\" class=\"detail\">");
                for (Field d : row.details()) {
                    sb.append("<span class=\"bt\">").append(esc(d.bt())).append("</span> ")
                            .append(esc(d.label())).append(": ").append(d.missing()
                                    ? "<span class=\"miss\">fehlt</span>" : multiline(d.value())).append("<br>");
                }
                sb.append("</td></tr>");
            }
        }
        sb.append("</table>");
    }

    private static String value(Field f) {
        if (f.hasValue()) {
            return multiline(f.value());
        }
        return f.missing() ? "<span class=\"miss\">fehlt</span>" : "<span class=\"none\">nicht angegeben</span>";
    }

    private static String multiline(String s) {
        return esc(s).replace("\n", "<br>");
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
