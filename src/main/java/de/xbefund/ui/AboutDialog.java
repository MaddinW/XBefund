package de.xbefund.ui;

import de.xbefund.AppInfo;
import de.xbefund.AppPaths;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** Info-Dialog: Programm, eingesetzte Prüfer und Regelwerke, Laufzeit, Lizenzen. */
final class AboutDialog extends JDialog {

    private record Row(String label, String value) {
    }

    AboutDialog(Frame owner, AppInfo.Versions v, AppPaths paths) {
        super(owner, "Info über " + AppInfo.NAME, true);

        List<Row> program = List.of(
                new Row("Programm", AppInfo.NAME),
                new Row("Version", v.app()),
                new Row("Ersteller", AppInfo.AUTHOR),
                new Row("Projektseite", AppInfo.URL),
                new Row("Lizenz", AppInfo.LICENSE + " · © 2026 " + AppInfo.AUTHOR));
        List<Row> checkers = List.of(
                new Row("Mustang", v.mustang() + "  (ZUGFeRD/Factur-X, PDF/A-3)"),
                new Row("KoSIT Validator", v.kosit()),
                new Row("Prüfkonfiguration", v.config()),
                new Row("Regeln EN 16931", v.en16931Schematron()),
                new Row("Regeln XRechnung", v.xrechnungSchematron()));
        List<Row> environment = List.of(
                new Row("Java-Laufzeit", System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")"),
                new Row("Betriebssystem", System.getProperty("os.name") + " " + System.getProperty("os.version")),
                new Row("Programmordner", paths.home().toString()));
        List<Row> licenses = List.of(
                new Row("Mustang", "Apache License 2.0 · github.com/ZUGFeRD/mustangproject"),
                new Row("KoSIT Validator", "Apache License 2.0 · github.com/itplr-kosit/validator"),
                new Row("Prüfkonfiguration", "Apache License 2.0 · github.com/itplr-kosit/validator-configuration-xrechnung"),
                new Row("Regeln EN 16931", "EUPL 1.2 · github.com/ConnectingEurope/eInvoicing-EN16931"),
                new Row("veraPDF", "Mozilla Public License 2.0 · github.com/veraPDF"),
                new Row("Saxon-HE", "Mozilla Public License 2.0 · saxonica.com"),
                new Row("PDFBox, FOP, Batik", "Apache License 2.0 · apache.org"),
                new Row("Noto Sans", "SIL Open Font License 1.1 · github.com/notofonts"),
                new Row("Java-Laufzeit", "GPL 2.0 mit Classpath Exception · Texte in runtime/legal"),
                new Row("Vollständige Liste", "THIRD-PARTY-NOTICES.md und licenses im Programmordner"));

        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(BorderFactory.createEmptyBorder(14, 16, 8, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.anchor = GridBagConstraints.WEST;

        JLabel title = new JLabel(AppInfo.NAME + " " + v.app());
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        add(content, c, title, 2);
        JLabel subtitle = new JLabel(AppInfo.SLOGAN + " XRechnung und ZUGFeRD offline prüfen, Fehler direkt im XML finden.");
        add(content, c, subtitle, 2);
        JLabel privacy = new JLabel("Alle Prüfungen laufen lokal. Rechnungsdaten verlassen den Rechner nicht.");
        privacy.setForeground(new Color(46, 125, 50));
        add(content, c, privacy, 2);
        JLabel network = new JLabel("Netzzugriff nur auf Wunsch: „Nach Updates suchen“ fragt Versionsnummern bei GitHub und Maven Central ab.");
        network.setForeground(new Color(85, 85, 85));
        add(content, c, network, 2);

        JLabel disclaimer = new JLabel("<html><b>Haftungsausschluss:</b> " + AppInfo.DISCLAIMER_SHORT + "<br>"
                + AppInfo.DISCLAIMER.substring(AppInfo.DISCLAIMER_SHORT.length()).trim() + "</html>");
        disclaimer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        add(content, c, disclaimer, 2);

        section(content, c, "Programm", program);
        section(content, c, "Prüfer und Regelwerke", checkers);
        section(content, c, "Umgebung", environment);
        section(content, c, "Lizenzen der Komponenten", licenses);

        JButton copy = new JButton("Versionsinfo kopieren");
        copy.setToolTipText("Kopiert alle Angaben in die Zwischenablage, z. B. für ein Support-Ticket");
        copy.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(asText(v, program, checkers, environment)), null);
            copy.setText("Kopiert ✔");
        });
        JButton close = new JButton("Schließen");
        close.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(copy);
        buttons.add(close);

        getContentPane().add(content, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(close);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private static void section(JPanel p, GridBagConstraints c, String heading, List<Row> rows) {
        JLabel h = new JLabel(heading);
        h.setFont(h.getFont().deriveFont(Font.BOLD));
        h.setBorder(BorderFactory.createEmptyBorder(12, 0, 4, 0));
        add(p, c, h, 2);
        for (Row r : rows) {
            c.gridx = 0;
            c.gridwidth = 1;
            c.insets = new Insets(1, 8, 1, 12);
            p.add(new JLabel(r.label() + ":"), c);
            c.gridx = 1;
            c.insets = new Insets(1, 0, 1, 0);
            JTextField value = new JTextField(r.value());
            value.setEditable(false);
            value.setBorder(null);
            value.setOpaque(false);
            p.add(value, c);
            c.gridy++;
        }
    }

    private static void add(JPanel p, GridBagConstraints c, JComponent comp, int width) {
        c.gridx = 0;
        c.gridwidth = width;
        c.insets = new Insets(0, 0, 2, 0);
        p.add(comp, c);
        c.gridy++;
    }

    @SafeVarargs
    private static String asText(AppInfo.Versions v, List<Row>... groups) {
        List<String> lines = new ArrayList<>();
        lines.add(AppInfo.NAME + " " + v.app());
        for (List<Row> g : groups) {
            for (Row r : g) {
                if (!r.label().equals("Programm") && !r.label().equals("Version")) {
                    lines.add(r.label() + ": " + r.value());
                }
            }
        }
        return String.join(System.lineSeparator(), lines);
    }
}
