# XBefund

**Der Röntgenblick für E-Rechnungen.** XRechnung und ZUGFeRD offline prüfen, Fehler direkt im XML finden.

> **Haftungsausschluss:** Technische Validierung, keine Steuer- oder Rechtsberatung. Alle Ergebnisse ohne Gewähr.
> Wenden Sie sich im Zweifel an eine Steuerberatung oder Rechtsanwaltskanzlei.

- **Mustang** (ZUGFeRD/Factur-X bis Version 2.6, PDF/A-3, EN 16931) als Bibliothek
- **KoSIT-Validator** mit der XRechnung-Prüfkonfiguration (UBL und CII), läuft als eigener Prozess
- Ergebnis je Prüfer getrennt; Sprung von jedem Befund zur Stelle im XML; Prüfbericht als PDF oder HTML
- Peppol-BIS-Billing-Rechnungen werden erkannt; die Peppol-Regeln selbst werden noch nicht vollständig geprüft
- Rechnungsvorschau mit den Daten der Rechnung, gegliedert nach EN 16931 (BT-/BG-Nummern), auch als PDF

## Benutzen

`dist\XBefund\XBefund.exe` starten oder Rechnungen (PDF/XML) darauf ziehen.
Die Runtime ist enthalten, es muss nichts installiert werden.

**Rechnungsvorschau:** Reiter „Rechnungsvorschau“ (Strg+2) zeigt Kopfdaten, Verkäufer, Käufer, Zahlung, Positionen,
Steuer und Summen mit den Geschäftsbegriffen der EN 16931 (z. B. BT-31 USt-IdNr.). Pflichtangaben, die im XML
fehlen, stehen rot oben und an der Stelle; wichtige Angaben ohne Wert (z. B. Verkäuferkennung) erscheinen als
„nicht angegeben“. Über „Vorschau als PDF…“ (Strg+P) wird sie als A4-PDF gespeichert. Die PDF ist eine
Datenvorschau aus dem XML, kein Original-Rechnungsdokument. Ohne Oberfläche:
`XBefund.exe --pdf rechnung.xml vorschau.pdf` (die Runtime-`java.exe` mit `de.xbefund.Main --pdf …`).
Unterstützt werden UBL (Invoice, CreditNote) und CII. Die PDF-Vorschau bettet die mitgelieferte
Noto Sans 2.015 (Regular/Bold, SIL OFL 1.1) ein und benötigt keine lokal installierten Schriften.

**Eingebettete Anhänge:** Enthält die Rechnung Dateien im XML (BT-125, UBL `EmbeddedDocumentBinaryObject`,
CII `AttachmentBinaryObject`), erscheint der Reiter „Anhänge“ (Strg+3) mit der Anzahl. PDFs und Bilder (PNG, JPEG, GIF)
werden direkt angezeigt (Zoom: Seitenbreite bis 200 %), jeder Anhang lässt sich speichern. „Extern öffnen“ gibt nur
PDF und Bilder an das Betriebssystem weiter, andere Dateitypen werden nie ausgeführt. Dateinamen aus der Rechnung
werden vor dem Speichern von Pfadanteilen und Sonderzeichen bereinigt.

### Sammelausgabe geprüfter Rechnungen

In der Dateiliste lassen sich mehrere Rechnungen mit Umschalt bzw. Strg (Windows)
oder ⌘ (macOS) auswählen. „Alle geprüften auswählen“ in Werkzeugleiste und Datei-Menü
markiert alle abgeschlossenen Prüfungen, einschließlich ungültiger bzw. fehlgeschlagener
Prüfungen; noch laufende Prüfungen bleiben ausgenommen. Strg+A/⌘A gilt dafür nur,
wenn die Dateiliste den Fokus hat. Die Einzelansicht folgt dem fokussierten ausgewählten Eintrag.

„Sammelausgabe…“ fragt genau einmal nach einem Zielordner und erzeugt pro Rechnung
`<Quelldateiname>_Pruefbericht.pdf` und `<Quelldateiname>_Vorschau.pdf`. Die bisherigen
Einzel-Ausgaben bleiben verfügbar. Namen werden plattformneutral bereinigt und bei
Konflikten mit `_2`, `_3` usw. ergänzt; bestehende Dateien werden nicht überschrieben.
Die Verarbeitung läuft im Hintergrund. Fehlt eine Vorschau oder tritt ein Ausgabefehler
auf, wird mit den übrigen Rechnungen fortgefahren. Bereits erzeugte Dateien bleiben
erhalten. Die Zusammenfassung nennt ausgewählte, vollständige und unvollständige/
fehlgeschlagene Rechnungen mit Fehlerursachen. Ein Abbruch der Ordnerauswahl erzeugt nichts.

Implementierung und Prüfungen: [Sammelausgabe](docs/batch-export.md).

## Einrichten (neuer Rechner)

### Werkzeuge und Testdaten

Nicht im Repository sind die portablen Werkzeuge (`tools\`) und die Beispielrechnungen (`samples\`).
Prüfregeln (`config\xrechnung\`) und KoSIT-Validator (`libs\`) sind enthalten, damit ohne Netz gebaut werden kann.

1. JDK 21 (Eclipse Temurin, ZIP für Windows x64) nach `tools\jdk` entpacken.
2. Maven 3.9.x (Binär-ZIP) nach `tools\maven` entpacken.
3. Beispielrechnungen holen: `powershell -ExecutionPolicy Bypass -File packaging\samples.ps1`
   (festgelegter Stand, passend zu `regression\baseline.tsv`).
4. Bauen: `packaging\package.ps1`; prüfen: `packaging\regression.ps1`.

## Entwickeln

| Zweck | Befehl |
|---|---|
| Bauen und Testen | `tools\maven\bin\mvn.cmd package` (mit `JAVA_HOME=tools\jdk`) |
| Starten (Entwicklung) | `XBefund.cmd [datei ...]` |
| Konsole | `XBefund.cmd --cli datei.pdf` |
| Auslieferung bauen | `powershell -ExecutionPolicy Bypass -File packaging\package.ps1` |

## Lokaler macOS-Prototyp (Apple Silicon)

`bash packaging/package-macos.sh` baut mit Tests eine lokale
`dist/macos/XBefund.app`. Standardmäßig werden das macOS-ARM64-JDK unter
`tools/jdk-mac/Contents/Home` und Maven unter `tools/maven-mac/bin/mvn` verwendet;
alternativ `JAVA_HOME` und `MVN` setzen. Der Maven-Cache liegt unter `tools/m2`.
Ein bestehendes App-Bundle muss vor einem erneuten Build verschoben werden.
Die POM ist die einzige Versionsquelle: aktuell `1.3.0` für Anwendung und beide
Bundle-Versionsfelder. Beide Paketierungsskripte lesen diese Version. Maven erzeugt
den versionsneutralen Dateinamen `target/xbefund.jar`. Für macOS muss die
Version aus drei Zahlen mit einer ersten Zahl größer null bestehen. Für einen
separaten Build-Ausgabeordner kann `MAC_DEST` gesetzt werden.

Die App enthält ihre ARM64-Runtime einschließlich `bin/java` für den KoSIT-Kindprozess.
KoSIT und Prüfregeln liegen unter `Contents/app/libs` und `Contents/app/config`;
der Launcher setzt `xbefund.home=$APPDIR` auf `Contents/app`, unabhängig vom
Arbeitsverzeichnis. Start im Finder per Doppelklick oder mit
`open dist/macos/XBefund.app`. Rechnungen zunächst über „Rechnungen öffnen…“ laden.

Das Skript erstellt nur ein App-Image, keinen Installer und kein DMG. Es fordert keine
Developer-ID-Signierung oder Notarisierung an; die von JDK/macOS verwendeten technischen
Ad-hoc-Signaturen sind keine veröffentlichungsfähige Signierung. Der Prototyp übernimmt
die mitgelieferten PDF-Schriften; Firmenzertifikate und Finder-Dateizuordnungen sind
noch nicht für macOS angepasst. Die Windows-Paketierung bleibt separat.

Lokaler Smoke-Test am 07.11.2026 (macOS ARM64, Temurin 21.0.13, Maven 3.9.11):
Maven-Build mit 30 erfolgreichen Tests; Start des Bundles über den Finder;
`mini-ubl.xml` und `mini-cii.xml` aus `src/test/resources/preview` geprüft und als
Rechnungsvorschau angezeigt. Beide Mini-Rechnungen haben fachliche Validierungsfehler,
aber keine technischen Ausführungsfehler. KoSIT startete als Kindprozess mit
`Contents/runtime/Contents/Home/bin/java`, Validator und Szenarien aus `Contents/app`
und einem Listener ausschließlich auf `127.0.0.1`. Beide Vorschauen wurden über die
App-Oberfläche als PDF nach `target/macos-bundle-ubl.pdf` und `target/macos-bundle-cii.pdf`
exportiert und anschließend mit PDFBox und der Bundle-Runtime gerendert.
ZUGFeRD-PDF-Eingaben mit eingebettetem XML und die vollständige externe Regression
sind damit noch nicht abgedeckt.

Die anschließende Absicherung von Version 1.0.1, vollständige Regression und
Verteilungsvoraussetzungen sind in [macOS-Verteilung](docs/macos-distribution.md) dokumentiert.
Die Regression läuft nach dem Build mit `bash packaging/regression-macos.sh` gegen
die unveränderte `regression/baseline.tsv`. Einzelergebnisse stehen unter
`target/macos-regression-results.tsv`, das Protokoll unter `target/macos-regression.log`.
Die Testdaten müssen zuvor auf die in `packaging/samples.ps1` festgelegten Commits
geladen werden; die macOS-Befehle stehen in der Verteilungsdokumentation.

## Aktualisieren (XRechnung-Regeln, KoSIT, Mustang)

| Schritt | Befehl |
|---|---|
| Prüfen, ob es Neues gibt (ändert nichts) | `packaging\update.ps1` |
| Einspielen, neu bauen, Regressionstest | `packaging\update.ps1 -Apply` |
| Zurück zum alten Stand | `packaging\update.ps1 -Rollback` |
| Abweichungen sind gewollt: neue Referenz | `packaging\regression.ps1 -Update` |
| Neu ausliefern | `packaging\package.ps1` |

Das Update sichert vorher nach `backup\`. Der Regressionstest (`packaging\regression.ps1`) prüft alle Dateien
in `samples\` und zeigt je Datei, was sich gegenüber `regression\baseline.tsv` geändert hat
(Urteile, Anzahl und Regel-IDs der Befunde). Vor dem Einspielen die Release-Hinweise lesen: Prüfregeln
und KoSIT-Validator müssen zusammenpassen; die Links zeigt `update.ps1` an.
Die Versionen im Programm und im Bericht werden aus den eingesetzten Dateien gelesen (`--versions`).

## Nach Updates suchen (in der App)

**Info → Nach Updates suchen…** vergleicht die eingesetzten Versionen von Prüfregeln, KoSIT-Validator und
Mustang mit den neuesten Veröffentlichungen (GitHub, Maven Central). Die App ändert dabei nichts; eingespielt
wird weiter mit `packaging\update.ps1` samt Regressionstest. Das ist der einzige Netzzugriff von XBefund,
er erfolgt nur auf Knopfdruck, und es gehen nur Versionsabfragen raus, keine Rechnungsdaten.
Der eingesetzte Stand der Prüfregeln steht in `config\xrechnung\RELEASE.txt` (schreibt `update.ps1`).

- Proxy: Es wird der in Windows eingestellte Proxy verwendet. Vertraut Java dem Zertifikat nicht (Firmennetz mit
  HTTPS-Prüfung), wird einmal mit der Windows-Zertifikatsablage wiederholt (`-Dxbefund.trust=windows` erzwingt das).
- Ohne Oberfläche: `java.exe -cp … de.xbefund.Main --updates`; Exit-Code 0 aktuell, 1 Update verfügbar, 2 Abfrage gescheitert.

## KoSIT im Dauerbetrieb

Beim ersten Prüfen startet XBefund den KoSIT-Validator als lokalen Dienst (nur `127.0.0.1`,
zufälliger Port) und beendet ihn nach 5 Minuten Leerlauf bzw. beim Schließen. Das spart das Neuladen der
Regeln je Datei (Größenordnung: 100 ms statt mehreren Sekunden). Startet der Dienst nicht, wird jede Datei
mit einem Einzelaufruf geprüft.

## Ordner

- `src\` Quellcode · `config\xrechnung\` Prüfregeln · `libs\` KoSIT-Validator
- `samples\` Beispielrechnungen von Mustang und KoSIT (nur zum Testen, per `packaging\samples.ps1`)
- `regression\` Referenzergebnisse des Regressionstests
- `packaging\` Skripte für Auslieferung, Update, Regressionstest, Beispiele
- `docs\` [Benutzerhilfe](docs/benutzerhilfe.md) · interne Dokumentation: [System und Code](docs/system-und-code-dokumentation.md) · [Sammelausgabe](docs/batch-export.md) · [macOS-Verteilung](docs/macos-distribution.md)
- `dist\` Ergebnis · `out\`, `build\`, `target\` erzeugte Dateien · `backup\` Sicherungen vor Updates

## Lizenz

Copyright 2026 Martin Weber. XBefund steht unter der [Apache License 2.0](LICENSE), die auch einen
Gewährleistungs- und Haftungsausschluss enthält. Die mitgelieferten Komponenten haben eigene Lizenzen, siehe
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) und den Ordner [licenses](licenses).

XBefund hieß bis Version 1.2.0 „Rechnungslupe“.
