package de.rechnungslupe.ui;

import javax.swing.JList;
import java.util.function.Predicate;
import java.util.stream.IntStream;

final class InvoiceSelection {
    private InvoiceSelection() { }

    static <T> void selectChecked(JList<T> list, Predicate<T> checked) {
        list.setSelectedIndices(IntStream.range(0, list.getModel().getSize())
                .filter(i -> checked.test(list.getModel().getElementAt(i))).toArray());
    }

    static <T> T current(JList<T> list) {
        int lead = list.getLeadSelectionIndex();
        return lead >= 0 && list.isSelectedIndex(lead) ? list.getModel().getElementAt(lead) : list.getSelectedValue();
    }
}
