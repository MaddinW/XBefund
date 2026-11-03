# Rechnungslupe

Offline-Werkzeug zur genauen Untersuchung von E-Rechnungen (XRechnung, ZUGFeRD/Factur-X) aus dem Support.

- **Mustang** (ZUGFeRD/Factur-X, PDF/A-3, EN 16931) als Bibliothek
- **KoSIT-Validator** mit der XRechnung-Prüfkonfiguration (UBL und CII), läuft als eigener Prozess
- Ergebnis je Prüfer getrennt; Sprung von jedem Befund zur Stelle im XML; HTML-Prüfbericht
- Rechnungsvorschau mit den Daten der Rechnung, gegliedert nach EN 16931 (BT-/BG-Nummern), auch als PDF

## Benutzen

`dist\Rechnungslupe\Rechnungslupe.exe` starten oder Rechnungen (PDF/XML) darauf ziehen.
Die Runtime ist enthalten, es muss nichts installiert werden.

**Rechnungsvorschau:** Reiter „Rechnungsvorschau“ (Strg+2) zeigt Kopfdaten, Verkäufer, Käufer, Zahlung, Positionen,
Steuer und Summen mit den Geschäftsbegriffen der EN 16931 (z. B. BT-31 USt-IdNr.). Pflichtangaben, die im XML
fehlen, stehen rot oben und an der Stelle; wichtige Angaben ohne Wert (z. B. Verkäuferkennung) erscheinen als
„nicht angegeben“. Über „Vorschau als PDF…“ (Strg+P) wird sie als A4-PDF gespeichert. Die PDF ist eine
Datenvorschau aus dem XML, kein Original-Rechnungsdokument. Ohne Oberfläche:
`Rechnungslupe.exe --pdf rechnung.xml vorschau.pdf` (die Runtime-`java.exe` mit `de.rechnungslupe.Main --pdf …`).
Unterstützt werden UBL (Invoice, CreditNote) und CII; die Schrift ist Arial aus dem Windows-Schriftenordner,
sonst Helvetica.

**Eingebettete Anhänge:** Enthält die Rechnung Dateien im XML (BT-125, UBL `EmbeddedDocumentBinaryObject`,
CII `AttachmentBinaryObject`), erscheint der Reiter „Anhänge“ (Strg+3) mit der Anzahl. PDFs und Bilder (PNG, JPEG, GIF)
werden direkt angezeigt (Zoom: Seitenbreite bis 200 %), jeder Anhang lässt sich speichern. „Extern öffnen“ gibt nur
PDF und Bilder an das Betriebssystem weiter, andere Dateitypen werden nie ausgeführt. Dateinamen aus der Rechnung
werden vor dem Speichern von Pfadanteilen und Sonderzeichen bereinigt.

## Einrichten (neuer Rechner)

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
| Starten (Entwicklung) | `Rechnungslupe.cmd [datei ...]` |
| Konsole | `Rechnungslupe.cmd --cli datei.pdf` |
| Auslieferung bauen | `powershell -ExecutionPolicy Bypass -File packaging\package.ps1` |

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
wird weiter mit `packaging\update.ps1` samt Regressionstest. Das ist der einzige Netzzugriff der Rechnungslupe,
er erfolgt nur auf Knopfdruck, und es gehen nur Versionsabfragen raus, keine Rechnungsdaten.
Der eingesetzte Stand der Prüfregeln steht in `config\xrechnung\RELEASE.txt` (schreibt `update.ps1`).

- Proxy: Es wird der in Windows eingestellte Proxy verwendet. Vertraut Java dem Zertifikat nicht (Firmennetz mit
  HTTPS-Prüfung), wird einmal mit der Windows-Zertifikatsablage wiederholt (`-Drechnungslupe.trust=windows` erzwingt das).
- Ohne Oberfläche: `java.exe -cp … de.rechnungslupe.Main --updates`; Exit-Code 0 aktuell, 1 Update verfügbar, 2 Abfrage gescheitert.

## KoSIT im Dauerbetrieb

Beim ersten Prüfen startet die Rechnungslupe den KoSIT-Validator als lokalen Dienst (nur `127.0.0.1`,
zufälliger Port) und beendet ihn nach 5 Minuten Leerlauf bzw. beim Schließen. Das spart das Neuladen der
Regeln je Datei (Größenordnung: 100 ms statt mehreren Sekunden). Startet der Dienst nicht, wird jede Datei
mit einem Einzelaufruf geprüft.

## Ordner

- `src\` Quellcode · `config\xrechnung\` Prüfregeln · `libs\` KoSIT-Validator
- `samples\` Beispielrechnungen von Mustang und KoSIT (nur zum Testen, per `packaging\samples.ps1`)
- `regression\` Referenzergebnisse des Regressionstests
- `packaging\` Skripte für Auslieferung, Update, Regressionstest, Beispiele
- `dist\` Ergebnis · `out\`, `build\`, `target\` erzeugte Dateien · `backup\` Sicherungen vor Updates
