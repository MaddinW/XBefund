package de.rechnungslupe.ui;

import de.rechnungslupe.model.Finding;
import de.rechnungslupe.report.HtmlReport;

import javax.swing.table.AbstractTableModel;
import java.util.List;

final class FindingsTableModel extends AbstractTableModel {

    static final int COL_SEVERITY = 0;
    static final int COL_SOURCE = 1;
    static final int COL_RULE = 2;
    static final int COL_MESSAGE = 3;

    private static final String[] NAMES = {"Schwere", "Prüfer", "Regel", "Meldung"};

    private List<Finding> findings = List.of();

    void setFindings(List<Finding> findings) {
        this.findings = findings;
        fireTableDataChanged();
    }

    Finding get(int modelRow) {
        return findings.get(modelRow);
    }

    @Override
    public int getRowCount() {
        return findings.size();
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
    public Class<?> getColumnClass(int column) {
        return column == COL_SEVERITY ? Finding.class : String.class;
    }

    @Override
    public Object getValueAt(int row, int column) {
        Finding f = findings.get(row);
        return switch (column) {
            case COL_SEVERITY -> f;
            case COL_SOURCE -> f.source().label() + (f.area().isBlank() ? "" : " · " + f.area());
            case COL_RULE -> f.ruleId();
            default -> f.message();
        };
    }

    static String severityLabel(Finding f) {
        return HtmlReport.label(f.severity());
    }
}
