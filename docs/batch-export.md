# Sammelausgabe für Prüfbericht und Rechnungsvorschau

Die Sammelausgabe erzeugt je Rechnung einen Prüfbericht und eine Rechnungsvorschau, beide als PDF
(bis Version 1.2.0 war der Prüfbericht HTML; die Nachweise unten stammen aus diesem Stand). Es entsteht keine zusammengeführte Datei. Prüfregeln und
Validierungslogik bleiben unverändert; bereits geprüfte Rechnungen werden nicht erneut validiert.

## Implementierung

- Die vorhandene Swing-JList verwendet MULTIPLE_INTERVAL_SELECTION. Die Einzelansicht
  und Einzel-Ausgaben folgen dem fokussierten ausgewählten Eintrag. Entfernen berücksichtigt
  alle markierten Einträge.
- „Alle geprüften auswählen“ und „Sammelausgabe…“ stehen in Werkzeugleiste und Datei-Menü.
  Alle abgeschlossenen Prüfungen sind auswählbar, auch ungültige oder technisch gescheiterte.
  Laufende Prüfungen werden bei „Alle“ ausgelassen; eine Auswahl mit laufender Prüfung kann
  noch nicht ausgegeben werden. Strg+A/⌘A ist nur an die Dateiliste gebunden, damit die
  Textauswahl in XML- und Suchfeldern erhalten bleibt.
- BatchExportRequest übernimmt eine unveränderliche Momentaufnahme vor dem einmaligen
  Swing-Ordnerdialog. Abbrechen startet keinen Worker und erzeugt keine Dateien.
- BatchExport verarbeitet die übernommenen ValidationResult-/InvoiceView-Objekte im Hintergrund.
  Es verwendet unmittelbar dieselben Generatoren wie die Einzel-Ausgabe: PdfReport.write
  und PreviewPdf.write. Es existiert kein zweiter Bericht- oder Vorschau-Renderer.
- Die Einzel-Ausgaben behalten ihren Speicherdialog, die Überschreib-Rückfrage und das
  anschließende optionale Öffnen. Die Sammelausgabe öffnet keine Datei automatisch.

## Namen, Konflikte und Fehler

Ausgang ist der Dateiname der Quellrechnung ohne letzte Erweiterung. Unzulässige Zeichen,
Steuerzeichen, problematische Randpunkte/-leerzeichen und Windows-Gerätenamen werden
plattformneutral behandelt. Lesbare Unicode-Namen bleiben erhalten. Der Basisname wird
auf 120 UTF-8-Bytes begrenzt, ohne Codepoints zu zerschneiden. Sehr tiefe Zielverzeichnisse
können weiterhin betriebssystemseitige Pfadgrenzen erreichen; das wird als Ausgabefehler gemeldet.

Bereits vorhandene Namen werden ohne Beachtung der Groß-/Kleinschreibung und nach
Unicode-Normalisierung berücksichtigt. Neue Namen werden mit Files.createFile/CREATE_NEW
reserviert. So überschreiben auch parallele Ausgaben desselben Namens keine bestehende
Datei. Die Generatoren schreiben vorher isoliert in eine temporäre Datei; erst danach
wird der endgültige Name reserviert und die Ausgabe übertragen. Das verhindert, dass
die eigene Fehlerbereinigung des PDF-Generators einen konkurrierenden Namen betrifft.
Bei Konflikten wird pro Ausgabedatei `_2`, `_3` usw. vor die Erweiterung gesetzt.
Bericht und Vorschau können deshalb unterschiedliche Zähler haben, wenn nur einer der
beiden ursprünglichen Namen schon vorhanden war.

Jede Ausgabedatei wird getrennt behandelt. Ein Fehler einer Vorschau verhindert nicht den
Bericht und nicht die Verarbeitung weiterer Rechnungen. Unvollständige Dateien des
fehlgeschlagenen Schreibversuchs werden nach Möglichkeit entfernt. Vollständige Dateien
bleiben erhalten. Eine Rechnung ist nur dann erfolgreich, wenn beide Ausgaben vorliegen;
fehlgeschlagene/unvollständige Rechnungen werden jeweils einmal gezählt. Die Abschlussanzeige
nennt Dateinamen und kurze Fehlerursachen. Ein fehlender bzw. unzugänglicher Zielordner wird
ebenfalls mit einer Zusammenfassung gemeldet.

## Automatisierte Prüfungen

Maven-Build mit vollständiger Testsuite: **50 Tests, 0 Fehler, 0 Auslassungen**.
Davon sind 19 neu: 10 Backend-Fälle, 5 Auswahl-/Dialogablauf-Fälle und 4 Format-Integrationstests.

Abgedeckt sind Einzel- und Mehrfachausgabe, alle abgeschlossenen Einträge, laufende Einträge,
Fokus der Einzelansicht, unveränderliche Auswahl, genau ein Dialog und Abbruch, UBL,
CII, ZUGFeRD-PDF mit eingebettetem XML, Rechnung mit PDF-Anhang, vorhandene Ziele,
gleiche Basisnamen, Groß-/Kleinschreibung, Unicode-Normalisierung, parallele Namensreservierung,
ungültige Dateinamen, fehlende Vorschau, gescheiterte Prüfung, Schreibfehler mit Bereinigung
und Weiterverarbeitung einer guten Rechnung nach einem Fehler in der Mitte der Auswahl.
Die vier Integrationstests benötigen die externen, fest versionierten Beispieldaten unter
samples; in diesem lokalen Lauf wurden alle vier ausgeführt. Ohne diese Daten werden
nur diese vier Fälle mit einer verständlichen Voraussetzungsmeldung ausgelassen.

Vollständige Regression mit der neu gebauten Bundle-Runtime und ihren Produktionsdateien:
**206/206 Referenzübereinstimmungen, 0 Abweichungen, 0 Dateiausnahmen und 0 fatale
Anwendungsbefunde**. Die Referenz wurde nicht aktualisiert. Absichtlich fehlerhafte
Testdokumente bleiben Bestandteil der Regression.

Die bisherigen Tests für HTML-Bericht, Rechnungsvorschau, PDF-Schriften, Parser und Anhänge
bleiben unverändert aktiv. Die neuen Tests vergleichen den Sammelbericht mit dem bestehenden
HTML-Generator und lesen die Vorschau-PDFs wieder mit PDFBox ein.

## Lokale Artefakte

- App-Bundle: `dist/macos/XBefund.app`.
- Maven-Protokoll: `target/batch-build.log`.
- Abschließender Bundle-Build: `target/batch-package.log`.
- Regression: `target/batch-regression.log` und `target/macos-regression-results.tsv`.
- GUI-Testdaten: `target/batch-smoke-input` (vier öffentliche Beispiele und ein bewusst
  rechnungsfremdes XML-Dokument).
- GUI-Ausgaben: `target/batch-smoke-output`.
- Prüfsummen der zwei absichtlich vorab vorhandenen Zieldateien:
  `target/batch-smoke-original.sha256`.

## Manueller macOS-Smoke-Test am 07.11.2026

Erfolgreich mit dem neu gebauten ARM64-Bundle geprüft:

- Drei Einträge per Umschalt-Auswahl markiert; Anzeige „3 ausgewählt“.
- „Alle geprüften auswählen“ markiert alle fünf abgeschlossenen Prüfungen.
- Ordnerauswahl abgebrochen: keine neuen Dateien, ursprüngliche Ziele unverändert.
- Zielordner einmal bestätigt: 5 ausgewählte Rechnungen, 4 vollständig erfolgreich,
  1 unvollständig und 9 neue Dateien (5 HTML-Berichte und 4 PDF-Vorschauen).
- ZUGFeRD-PDF mit eingebettetem XML und Rechnung mit PDF-Anhang erfolgreich ausgegeben.
- Fehlerhaftes Dokument in einem weiteren Lauf an zweiter Stelle: die danach folgenden
  CII-, ZUGFeRD- und Anhang-Rechnungen wurden weiterhin ausgegeben. Zusammenfassung nennt
  korrekt die fehlende Vorschau und ihren Dokumentnamen.
- Erneute Ausgabe in denselben Ordner: neue nummerierte Namen statt Überschreiben.
  Die Ordnerauswahl öffnet dafür jetzt den Elternordner des zuletzt verwendeten Ziels,
  sodass dieser Ordner direkt erneut ausgewählt werden kann.
- Bestehende Einzel-Ausgabe einer ZUGFeRD-Rechnung: HTML-Bericht und PDF-Vorschau
  über die bisherigen Dialoge erfolgreich gespeichert.

Nach den Testläufen einschließlich des Abschlusslaufs mit temporärer Zwischenablage
enthält der Zielordner 40 Dateien, einschließlich der zwei anfänglichen
Konfliktdateien und der zwei Einzel-Ausgaben. Die SHA256-Prüfung bestätigt, dass beide
anfänglichen Zieldateien unverändert sind. Es bleiben keine temporären Ausgabedateien zurück.
Der absichtlich rechnungsfremde fünfte Eintrag
hat Berichte, aber erwartungsgemäß keine Vorschau-PDF. Ein Teilbericht bleibt also bewusst
erhalten; eine unvollständige Rechnung zählt nicht als vollständig erfolgreich.

Die Auslieferung bleibt ein lokaler Kandidat 1.0.1. Es erfolgten keine Änderungen an der
Windows-Paketierung, keine Signierung/Notarisierung und keine DMG-/PKG-Erstellung.

## Geänderte Dateien dieses Auftrags

- `src/main/java/de/xbefund/ui/MainWindow.java`: Mehrfachauswahl, Aktionen, Ordnerdialog,
  Hintergrundlauf und Zusammenfassung; Einzel-Ausgabe verwendet den fokussierten Eintrag.
- `src/main/java/de/xbefund/report/BatchExport.java`: vorhandene Generatoren orchestrieren,
  Dateinamen reservieren/bereinigen und Ergebnisse je Rechnung sammeln.
- `src/main/java/de/xbefund/ui/BatchExportRequest.java`: Auswahl und Ordnerwahl voneinander trennen.
- `src/main/java/de/xbefund/ui/InvoiceSelection.java`: gemeinsame Auswahl-/Fokusregeln.
- `src/test/java/de/xbefund/report/BatchExportTest.java`: Ausgabe, Namen und Fehlerisolation.
- `src/test/java/de/xbefund/report/BatchExportIntegrationTest.java`: vier reale Eingabeformate.
- `src/test/java/de/xbefund/ui/BatchExportSelectionTest.java`: Mehrfach-/Gesamtauswahl und Abbruch.
- `README.md`, `docs/batch-export.md`: Nutzung und Prüfergebnisse.

Andere bereits zuvor vorhandene Änderungen im Arbeitsstand wurden erhalten. Windows wurde
in diesem Schritt nicht praktisch ausgeführt; die neue Implementierung verwendet ausschließlich
Swing und Java-Path-/Files-APIs.
