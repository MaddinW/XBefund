package de.rechnungslupe.ui;

import de.rechnungslupe.report.BatchExport;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Die Auswahl wird vor dem Dialog eingefroren; Abbrechen startet keine Arbeit. */
record BatchExportRequest(List<BatchExport.Item> items, Path directory) {
    BatchExportRequest { items = List.copyOf(items); }

    static Optional<BatchExportRequest> choose(List<BatchExport.Item> items, Supplier<Path> chooser) {
        List<BatchExport.Item> snapshot = List.copyOf(items);
        if (snapshot.isEmpty()) return Optional.empty();
        Path directory = chooser.get();
        return directory == null ? Optional.empty() : Optional.of(new BatchExportRequest(snapshot, directory));
    }
}
