package de.rechnungslupe.ui;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;
import de.rechnungslupe.update.UpdateCheck;
import de.rechnungslupe.update.UpdateCheck.Item;
import de.rechnungslupe.update.UpdateCheck.Status;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.ExecutionException;

/** Zeigt, ob es neuere Versionen von Prüfregeln, KoSIT-Validator und Mustang gibt. Ändert nichts. */
final class UpdateDialog extends JDialog {

    private static final Color GREEN = new Color(46, 125, 50);
    private static final Color ORANGE = new Color(178, 106, 0);
    private static final Color RED = new Color(198, 40, 40);
    private static final Color GRAY = new Color(117, 117, 117);

    private final AppInfo.Versions versions;
    private final AppPaths paths;

    private final ItemsModel model = new ItemsModel();
    private final JTable table = new JTable(model);
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel summary = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar();
    private final JButton again = new JButton("Erneut prüfen");
    private final JButton openNotes = new JButton("Release-Hinweise öffnen");

    UpdateDialog(Frame owner, AppInfo.Versions versions, AppPaths paths) {
        super(owner, "Nach Updates suchen", false);
        this.versions = versions;
        this.paths = paths;

        JLabel intro = new JLabel("<html><body style='width: 650px'>Die Abfrage vergleicht die eingesetzten Versionen mit den neuesten Veröffentlichungen. "
                + "Dabei werden nur Versionsnummern bei GitHub und Maven Central abgefragt; "
                + "es werden keine Rechnungsdaten übertragen und nichts geändert.</html>");
        intro.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));

        table.setRowHeight(table.getRowHeight() + 8);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setDefaultRenderer(Object.class, new CellRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(170);
        table.getColumnModel().getColumn(1).setPreferredWidth(200);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(3).setPreferredWidth(170);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelected();
            }
        });
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(700, 4 * table.getRowHeight() + 8));

        summary.setFont(summary.getFont().deriveFont(Font.BOLD));
        statusLabel.setForeground(new Color(85, 85, 85));
        statusLabel.setPreferredSize(new Dimension(650, statusLabel.getPreferredSize().height));
        progress.setIndeterminate(true);
        progress.setVisible(false);

        JLabel hint = new JLabel("<html><body style='width: 650px'>Neue Versionen werden nicht in der Rechnungslupe eingespielt, sondern von den Betreuern "
                + "des Programms geprüft und als neue Fassung verteilt (<code>packaging\\update.ps1</code>, siehe README). "
                + "Vorher bitte die Release-Hinweise lesen: Prüfregeln und KoSIT-Validator müssen zusammenpassen.</html>");
        hint.setForeground(new Color(85, 85, 85));
        hint.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

        JPanel north = new JPanel();
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[]{intro, summary}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            north.add(c);
        }
        north.add(Box.createVerticalStrut(4));
        progress.setAlignmentX(Component.LEFT_ALIGNMENT);
        north.add(progress);

        JPanel south = new JPanel(new BorderLayout());
        JPanel info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(Box.createVerticalStrut(6));
        info.add(statusLabel);
        info.add(hint);
        south.add(info, BorderLayout.CENTER);

        again.addActionListener(e -> start());
        openNotes.setEnabled(false);
        openNotes.addActionListener(e -> openSelected());
        JButton close = new JButton("Schließen");
        close.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(openNotes);
        buttons.add(again);
        buttons.add(close);
        south.add(buttons, BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout());
        content.setBorder(BorderFactory.createEmptyBorder(14, 16, 8, 16));
        content.add(north, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        getContentPane().add(content);

        getRootPane().setDefaultButton(close);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setLocationRelativeTo(owner);
    }

    /** Startet die Abfrage im Hintergrund; der Dialog bleibt bedienbar. */
    void start() {
        again.setEnabled(false);
        openNotes.setEnabled(false);
        progress.setVisible(true);
        summary.setText("Prüfe auf neue Versionen …");
        summary.setForeground(Color.DARK_GRAY);
        statusLabel.setText(" ");
        model.set(List.of());

        new SwingWorker<List<Item>, Void>() {
            @Override
            protected List<Item> doInBackground() {
                return UpdateCheck.run(versions, paths, versions.app());
            }

            @Override
            protected void done() {
                progress.setVisible(false);
                again.setEnabled(true);
                try {
                    show(get());
                } catch (InterruptedException | ExecutionException e) {
                    summary.setText("Die Abfrage ist fehlgeschlagen.");
                    summary.setForeground(RED);
                    statusLabel.setText(String.valueOf(e.getCause() == null ? e : e.getCause()));
                }
            }
        }.execute();
    }

    private void show(List<Item> items) {
        model.set(items);
        long updates = items.stream().filter(i -> i.status() == Status.UPDATE).count();
        long failed = items.stream().filter(i -> i.status() == Status.FAILED).count();
        if (failed == items.size()) {
            summary.setText("Keine Verbindung: Es konnte keine Quelle abgefragt werden.");
            summary.setForeground(RED);
        } else if (updates > 0) {
            summary.setText(updates + (updates == 1 ? " Baustein hat" : " Bausteine haben") + " eine neuere Version.");
            summary.setForeground(ORANGE);
        } else if (failed > 0) {
            summary.setText("Soweit abfragbar, ist alles aktuell. Nicht alle Quellen waren erreichbar.");
            summary.setForeground(ORANGE);
        } else {
            summary.setText("Alles aktuell.");
            summary.setForeground(GREEN);
        }
        if (failed == items.size()) {
            statusLabel.setText("Ursache: " + items.get(0).note());
            statusLabel.setToolTipText(items.get(0).note());
        } else {
            statusLabel.setText(" ");
        }
        table.getSelectionModel().setSelectionInterval(0, 0);
        pack();
    }

    private void showSelected() {
        int row = table.getSelectedRow();
        openNotes.setEnabled(row >= 0 && !model.items.get(row).url().isEmpty());
        if (row >= 0 && !model.items.get(row).note().isEmpty()) {
            Item i = model.items.get(row);
            statusLabel.setText(i.name() + ": " + i.note());
            statusLabel.setToolTipText(i.note());
        } else {
            statusLabel.setText(" ");
            statusLabel.setToolTipText(null);
        }
    }

    private void openSelected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(model.items.get(row).url()));
            } else {
                statusLabel.setText("Kein Browser verfügbar. Adresse: " + model.items.get(row).url());
            }
        } catch (IOException | RuntimeException e) {
            statusLabel.setText("Browser konnte nicht gestartet werden. Adresse: " + model.items.get(row).url());
        }
    }

    // ------------------------------------------------------------------ Tabelle

    private static final class ItemsModel extends AbstractTableModel {
        private static final String[] NAMES = {"Baustein", "Eingesetzt", "Neueste", "Status"};
        List<Item> items = List.of();

        void set(List<Item> items) {
            this.items = items;
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return items.size();
        }

        @Override
        public int getColumnCount() {
            return NAMES.length;
        }

        @Override
        public String getColumnName(int column) {
            return NAMES[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            Item i = items.get(row);
            return switch (column) {
                case 0 -> i.name();
                case 1 -> i.installed();
                case 2 -> i.latest().isEmpty() ? "–" : i.latest();
                default -> i.status().label();
            };
        }
    }

    private final class CellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, selected, focus, row, col);
            l.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            if (col == 3 && !selected) {
                Status s = model.items.get(row).status();
                l.setForeground(switch (s) {
                    case CURRENT -> GREEN;
                    case UPDATE -> ORANGE;
                    case FAILED -> RED;
                    case UNKNOWN -> GRAY;
                });
                l.setFont(l.getFont().deriveFont(Font.BOLD));
            }
            return l;
        }
    }
}
