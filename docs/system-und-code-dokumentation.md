# XBefund – interne System- und Code-Dokumentation

Stand: Version 1.3.0 (POM, Tag `v1.3.0`) vom 26.12.2026. Bis Version 1.2.0 hieß das Programm „Rechnungslupe“.
Zielgruppe: Entwicklerinnen und Entwickler, die XBefund warten, erweitern oder ausliefern.
Anwenderhinweise stehen in der [README](../README.md); diese Datei beschreibt, **wie das System gebaut ist und warum**.

Ergänzende Dokumente:

- [Sammelausgabe](batch-export.md) – Entwurfsentscheidungen und Prüfnachweise der Sammelausgabe
- [macOS-Verteilung](macos-distribution.md) – Bundle, Schriften, Versionierung, Signierung (Aussagen dort beziehen sich zum Teil auf den Stand 1.0.1)

---

## Inhalt

1. [Zweck und Abgrenzung](#1-zweck-und-abgrenzung)
2. [Technologie und Abhängigkeiten](#2-technologie-und-abhängigkeiten)
3. [Systemarchitektur](#3-systemarchitektur)
4. [Ablauf einer Prüfung](#4-ablauf-einer-prüfung)
5. [Code-Referenz nach Paketen](#5-code-referenz-nach-paketen)
6. [Fachlogik im Detail](#6-fachlogik-im-detail)
7. [Oberfläche](#7-oberfläche)
8. [Start, Kommandozeile und Systemeigenschaften](#8-start-kommandozeile-und-systemeigenschaften)
9. [Build, Tests und Regression](#9-build-tests-und-regression)
10. [Auslieferung (Windows, macOS)](#10-auslieferung-windows-macos)
11. [Pflege der Prüfregeln und Bibliotheken](#11-pflege-der-prüfregeln-und-bibliotheken)
12. [Sicherheit und Datenschutz](#12-sicherheit-und-datenschutz)
13. [Erweiterungsleitfaden](#13-erweiterungsleitfaden)
14. [Bekannte Einschränkungen und technische Schulden](#14-bekannte-einschränkungen-und-technische-schulden)
15. [Glossar](#15-glossar)

---

## 1. Zweck und Abgrenzung

XBefund ist ein **Offline-Desktopwerkzeug für den Support**, mit dem E-Rechnungen (XRechnung, ZUGFeRD/Factur-X) genau untersucht werden. Es leistet drei Dinge:

| Funktion | Kern | Ergebnis |
|---|---|---|
| **Prüfen** | Mustang-Bibliothek und KoSIT-Validator laufen nebeneinander | Urteil je Prüfer, zusammengeführte Befundliste, Sprung zur Fundstelle im XML, Prüfbericht als PDF oder HTML |
| **Anzeigen** | eigener Parser für UBL und CII | Rechnungsvorschau nach EN 16931 (BT-/BG-Nummern), auch als PDF; eingebettete Anhänge (BT-125) |
| **Pflegen** | Skripte unter `packaging/` | Update von Regeln/Bibliotheken, Regressionstest, Auslieferung für Windows und macOS |

Bewusste Grenzen:

- **Kein Netzzugriff außer auf Knopfdruck** („Nach Updates suchen“, nur Versionsabfragen – siehe [12](#12-sicherheit-und-datenschutz)).
- Die Vorschau-PDF ist eine **Datenvorschau aus dem XML**, kein Original-Rechnungsdokument (steht auch im Fußtext jeder erzeugten PDF).
- XBefund **verändert keine Rechnungen** und führt keine Dateien aus, die in Rechnungen eingebettet sind.
- Es gibt keine Persistenz (keine Einstellungen, keine Datenbank). Der Zustand lebt nur in der laufenden Sitzung.

---

## 2. Technologie und Abhängigkeiten

| Bereich | Festlegung | Quelle |
|---|---|---|
| Sprache / Java | Java 21 (`maven.compiler.release=21`), Records, `sealed`, Switch-Ausdrücke | [pom.xml](../pom.xml) |
| Oberfläche | Swing (System-Look-and-Feel), kein Framework | `ui/` |
| Build | Maven 3.9.x; JAR heißt versionsneutral `target/xbefund.jar`, Abhängigkeiten werden nach `target/lib` kopiert (`maven-dependency-plugin`, Phase `package`) | [pom.xml](../pom.xml) |
| Tests | JUnit Jupiter 5.11.4 | [pom.xml](../pom.xml) |
| Prüfung 1 | **Mustang Validator** 2.27.0 (`org.mustangproject:validator`, bringt u. a. veraPDF, PDFBox, Saxon-HE, ph-schematron mit) – **als Bibliothek im Prozess** | `<mustang.version>` |
| Prüfung 2 | **KoSIT-Validator** (Standalone-JAR, Version wird aus dem JAR gelesen) mit der **XRechnung-Prüfkonfiguration** – **als eigener Prozess** | `libs/`, `config/xrechnung/` |
| PDF-Erzeugung | Apache FOP 2.12 (transitiv über Mustang), Schrift Noto Sans 2.015 aus dem JAR | `PreviewPdf`, `src/main/resources/fonts/` |
| PDF-Anzeige | Apache PDFBox 3.0.8 (transitiv) für Anhänge | `PdfView` |
| Logging | `slf4j-nop` (SLF4J wird stumm geschaltet); `org.verapdf` und `org.apache.fop` werden per `java.util.logging` auf `SEVERE` gesetzt | `Main`, `PreviewPdf` |

Direkte Abhängigkeiten im POM sind nur Mustang, `slf4j-nop` und JUnit. Alles Weitere (78 JARs in `target/lib`, u. a. Saxon, Batik, FOP, PDFBox, JAXB, ph-*) kommt transitiv über Mustang.

**Warum der KoSIT-Validator ein eigener Prozess ist:** Er bringt eigene Saxon-/XML-Bibliotheken mit, die mit denen von Mustang kollidieren könnten. Das KoSIT-JAR darf deshalb **nie** in den Haupt-Classpath der Anwendung geraten (siehe [10](#10-auslieferung-windows-macos): Es wird erst *nach* `jpackage` ins Paket kopiert).

---

## 3. Systemarchitektur

### 3.1 Überblick

```mermaid
flowchart LR
    subgraph JVM["XBefund (ein Java-Prozess)"]
        UI["ui.MainWindow<br/>(Swing, EDT)"]
        W["Worker-Thread 'pruefung'<br/>(Einzel-Thread)"]
        IV["engine.InvoiceValidator"]
        ME["engine.MustangEngine<br/>(Mustang als Bibliothek)"]
        KE["engine.KositEngine"]
        KD["engine.KositDaemon"]
        PV["preview.*<br/>InvoiceParser, Mappings,<br/>Attachments, PreviewHtml/Pdf"]
        RP["report.PdfReport, HtmlReport<br/>report.BatchExport"]
        UP["update.UpdateCheck"]
    end
    KOSIT[["KoSIT-Validator<br/>(Kindprozess, nur 127.0.0.1)"]]
    NET[("GitHub API<br/>Maven Central")]

    UI -->|Datei| W --> IV
    IV --> ME
    IV --> KE --> KD -->|HTTP POST| KOSIT
    KE -. Rückfall: Einzelaufruf .-> KOSIT
    W --> PV
    UI --> RP
    UI --> PV
    UI -->|nur auf Knopfdruck| UP --> NET
```

- **Ein Prozess für die Anwendung**, plus bei Bedarf **ein Kindprozess** für KoSIT. Mehr gibt es nicht.
- Die UI bekommt Ergebnisse als unveränderliche Datenobjekte (`ValidationResult`, `InvoiceView`) und rendert sie. Prüfen, Vorschau-Parser und Berichte kennen die UI nicht (Abhängigkeitsrichtung: `ui → report/preview/engine/update → model`).
- Die **Vorschau ist von der Prüfung unabhängig**: Sie nutzt weder Mustang noch KoSIT, sondern liest das XML selbst (DOM + XPath, JDK-eigene Implementierung).

### 3.2 Paketstruktur

```
de.xbefund
├── Main, AppInfo, AppPaths     Einstieg, Versionsermittlung, Pfade
├── engine/                     Prüfung (Mustang, KoSIT, Zusammenführung)
├── model/                      Ergebnis-Datentypen (Records/Enums)
├── preview/                    Rechnungsvorschau, Anhänge, PDF der Vorschau
├── report/                     Prüfbericht (PDF, HTML), Sammelausgabe
├── update/                     Versionsabfrage (GitHub, Maven Central)
└── ui/                         Swing-Oberfläche
```

### 3.3 Verzeichnislayout

**Entwicklungsstand (Repository)**

| Pfad | Inhalt | im Git? |
|---|---|---|
| `src/main`, `src/test` | Quellcode, Ressourcen (Schriften), Testdaten (`mini-ubl.xml`, `mini-cii.xml`) | ja |
| `config/xrechnung/` | offizielle KoSIT-Prüfkonfiguration, **byte-genau** (`.gitattributes`: `-text`); `RELEASE.txt` enthält den eingesetzten Release-Tag | ja |
| `libs/kosit-validator-standalone.jar` | KoSIT-Validator | ja (Binärdatei) |
| `regression/baseline.tsv` | Referenzergebnisse des Regressionstests (206 Dateien) | ja |
| `packaging/` | Skripte für Auslieferung, Update, Regression, Beispiele | ja |
| `docs/` | diese Dokumentation | ja |
| `LICENSE`, `NOTICE`, `THIRD-PARTY-NOTICES.md`, `licenses/` | eigene Lizenz (Apache-2.0), Komponenten Dritter und ihre Lizenztexte; bei neuen Abhängigkeiten nachführen | ja |
| `tools/` | portables JDK 21 und Maven (`tools/jdk`, `tools/maven`; macOS: `tools/jdk-mac`, `tools/maven-mac`, `tools/m2`) | **nein** |
| `samples/` | Beispielrechnungen aus `mustangproject` und `xrechnung-testsuite` (fester Commit) | **nein** |
| `target/`, `build/`, `dist/`, `out/` | Build-Ergebnisse | nein |
| `backup/` | Sicherungen vor Updates (`packaging/update.ps1`) | nein |

**Ausgeliefert (Windows `dist\XBefund\`, macOS `XBefund.app/Contents/`)**

```
XBefund.exe  bzw. MacOS/XBefund     Launcher (jpackage)
runtime/                                         jlink-Runtime inkl. bin/java (wird auch für KoSIT benutzt)
app/
├── xbefund.jar + alle Abhängigkeits-JARs  Haupt-Classpath
├── libs/kosit-validator-standalone.jar          erst nach jpackage kopiert
├── config/xrechnung/                            Prüfkonfiguration inkl. scenarios.xml
├── LICENSE, NOTICE, THIRD-PARTY-NOTICES.md      eigene Lizenz und Komponentenliste
└── licenses/                                    Lizenztexte inkl. NotoSans-OFL.txt
```

Der Launcher setzt `-Dxbefund.home=$APPDIR` (= `app/`), damit `libs/` und `config/` unabhängig vom Arbeitsverzeichnis gefunden werden.

### 3.4 Prozess- und Thread-Modell

| Thread / Prozess | Aufgabe | Anmerkung |
|---|---|---|
| Swing-EDT | gesamte UI | alle Anzeigeänderungen laufen hier (`SwingUtilities.invokeLater`) |
| `pruefung` (Einzel-Thread-Executor, Daemon) | `MainWindow.run(Entry)`: Prüfung + XML lesen + Vorschau + Anhänge parsen | Dateien werden **nacheinander** geprüft |
| `SwingWorker` (Sammelausgabe, PDF-Export) | FOP-Lauf und Dateischreiben | FOP braucht beim ersten Aufruf einige Sekunden |
| `pdf-anzeige` (je `PdfView`) | PDFBox-Seiten im Hintergrund rendern | Cache für 6 Seiten |
| `kosit-leerlauf` (Daemon) | prüft alle 30 s, ob der KoSIT-Dienst 5 Minuten ungenutzt ist | beendet ihn dann |
| Shutdown-Hooks | `InvoiceValidator.cleanUp` löscht Arbeitsverzeichnisse, `KositDaemon.stop` beendet den Kindprozess | best effort |
| Kindprozess KoSIT | HTTP-Server auf `127.0.0.1:<Zufallsport>`, 2 Arbeitsthreads | `-Xmx1g -XX:+UseSerialGC` |

---

## 4. Ablauf einer Prüfung

```mermaid
sequenceDiagram
    participant U as MainWindow (EDT)
    participant W as Worker 'pruefung'
    participant V as InvoiceValidator
    participant M as MustangEngine
    participant K as KositEngine/-Daemon
    participant P as InvoiceParser/Attachments

    U->>W: addFiles → submit(run(entry))
    W->>V: validate(Datei)
    V->>V: Temp-Verzeichnis 'xbefund-…' anlegen
    V->>M: validate(Datei)  [PDF oder XML]
    M-->>V: Outcome (Urteil, Format, Profil, Befunde, Bericht-XML)
    alt PDF
        V->>V: eingebettetes XML mit ZUGFeRDImporter lesen → <Name>-eingebettet.xml
    end
    opt XML vorhanden
        V->>K: validate(xml, workDir/kosit)
        K-->>V: Outcome (Szenario passt?, akzeptiert?, Befunde, Bericht-Datei)
    end
    opt XML vorhanden
        V->>V: ServiceDateCheck.check(xml)  [§ 14 UStG, Leistungsdatum]
    end
    V-->>W: ValidationResult
    W->>W: XML-Bytes lesen, Text dekodieren, ggf. einrücken, Zeilenindex bauen
    W->>P: Attachments.parse + InvoiceParser.parse
    W->>U: invokeLater(Liste neu zeichnen, ggf. show(entry))
```

Schritte in [InvoiceValidator.validate](../src/main/java/de/xbefund/engine/InvoiceValidator.java):

1. **Mustang** prüft *immer* die Originaldatei (PDF/A-3, ZUGFeRD/Factur-X, XML-Regeln). Wirft Mustang eine `RuntimeException`, entsteht ein `FATAL`-Befund der Quelle `XBEFUND` und das Mustang-Urteil ist `INVALID`.
2. **XML ermitteln:** bei PDF wird das eingebettete XML herausgezogen (fehlt es, entsteht ein `ERROR`-Befund, KoSIT bleibt `NOT_APPLICABLE`); bei XML-Dateien ist die Datei selbst das XML.
3. **KoSIT** prüft das XML. Passt kein KoSIT-Szenario zum Dokument:
   - bei PDF: `INFO`-Befund, KoSIT-Urteil `NOT_APPLICABLE` (typisch für ZUGFeRD-Profile MINIMUM/BASIC WL/EXTENDED);
   - bei Peppol BIS Billing (erkannt an BT-24, [`PeppolCheck`](../src/main/java/de/xbefund/engine/PeppolCheck.java)): `INFO`-Befund `PEPPOL-NICHT-GEPRUEFT` der Quelle `XBEFUND`, KoSIT-Urteil `NOT_APPLICABLE`;
   - bei sonstigem reinem XML: `ERROR`-Befund, KoSIT-Urteil `INVALID`.
   Ein Start- oder Aufruffehler von KoSIT ergibt einen `FATAL`-Befund (`XBEFUND`) und `INVALID`.
4. **Eigene Regeln:** [`ServiceDateCheck`](../src/main/java/de/xbefund/engine/ServiceDateCheck.java) prüft das XML auf ein Leistungsdatum (siehe [6.7](#67-eigene-regeln-leistungsdatum)). Die Befunde haben die Quelle `XBEFUND` und den Bereich `ustg`.
5. **Gesamturteil:** `valid = (mustang != INVALID) && (kosit != INVALID)`. `NOT_APPLICABLE` zählt also nicht gegen die Rechnung. Befunde der eigenen Regeln (`ServiceDateCheck`) gehen bewusst **nicht** in das Urteil ein.
6. **Formatbeschreibung:** „PDF mit eingebettetem XML (<Syntax>)“, „PDF ohne Rechnungs-XML“, die von Mustang erkannte Syntax, „XML“ oder „kein lesbares XML“ (kein Wurzelelement lesbar).

Danach liest `MainWindow.run` das XML (UTF‑8, bei Dekodierfehlern ISO‑8859‑1; BOM wird entfernt), rückt einzeilige XML-Dateien ein (`prettyIfNeeded`: weniger als 6 Zeilen → Einrückung per JDK-XSLT), baut den `XmlLineIndex` und füllt `Entry.preview`/`previewError` sowie `Entry.attachments`.

---

## 5. Code-Referenz nach Paketen

### 5.1 Wurzelpaket

| Klasse | Aufgabe |
|---|---|
| [`Main`](../src/main/java/de/xbefund/Main.java) | Einstieg. Verteilt auf GUI, `--cli`, `--versions`, `--updates`, `--pdf` (siehe [8](#8-start-kommandozeile-und-systemeigenschaften)). Setzt `java.net.useSystemProxies=true` (Standard) vor jeder Netznutzung. |
| [`AppPaths`](../src/main/java/de/xbefund/AppPaths.java) | Pfade zu KoSIT-JAR, `config/xrechnung`, `scenarios.xml` und zur laufenden `java`-Executable (`java.home`). Basis ist `-Dxbefund.home`, sonst das Arbeitsverzeichnis. `checkInstallation()` liefert eine Fehlermeldung, wenn JAR oder Szenarien fehlen. |
| [`AppInfo`](../src/main/java/de/xbefund/AppInfo.java) | Liest Versionen **aus den eingesetzten Dateien**: App (`pom.properties` im JAR, sonst `dev`), Mustang (`pom.properties` der Bibliothek), KoSIT (`app-info.properties` im KoSIT-JAR), Prüfkonfiguration und die beiden Schematron-Versionen (aus `<name>`, `<date>`, `<description>` in `scenarios.xml` per Regex). Nicht lesbar → `unbekannt`. |

### 5.2 `model` – Ergebnisobjekte

| Typ | Inhalt |
|---|---|
| `Finding` (Record) | `source`, `severity`, `ruleId`, `message`, `location`, `area`; `null` wird zu `""` normalisiert |
| `Severity` | `INFO < WARNING < ERROR < FATAL` (Reihenfolge = Sortierung in der UI); `isError()` = ERROR oder FATAL |
| `Source` | `MUSTANG`, `KOSIT`, `XBEFUND` (technische Befunde der Anwendung selbst) mit deutschem Label |
| `Verdict` | `VALID`, `INVALID`, `NOT_APPLICABLE` |
| `ValidationResult` (Record) | Datei, Format, Profil, Gesamturteil, Urteile beider Prüfer, Befundliste, Pfad des extrahierten XML, Pfad des KoSIT-Berichts, Mustang-Bericht (XML-String); `count(Severity)` |

### 5.3 `engine` – Prüfung

| Klasse | Aufgabe |
|---|---|
| [`InvoiceValidator`](../src/main/java/de/xbefund/engine/InvoiceValidator.java) | Orchestrierung (siehe [4](#4-ablauf-einer-prüfung)). Besitzt je Instanz eine `MustangEngine` und eine `KositEngine`. Legt pro Prüfung ein Temp-Verzeichnis `xbefund-*` an und löscht alle per Shutdown-Hook. PDF-Erkennung: Endung `.pdf` **oder** Magic `%PDF-`. |
| [`MustangEngine`](../src/main/java/de/xbefund/engine/MustangEngine.java) | Ruft `ZUGFeRDValidator.validate(pfad)` auf, übersetzt `ValidationResultItem` in `Finding` (`ESeverity`: notice→INFO, warning→WARNING, error→ERROR, fatal/exception→FATAL). `cleanMessage` entfernt das Regel-Präfix `[…]-` und den Anhang `[ID …] from …xslt)`; interne Mustang-Fehlermeldungen („Cannot invoke…“) werden erklärt. `cleanLocation` macht aus `/*:Name[namespace-uri()='…'][1]` ein lesbares `/Name[1]`. |
| [`KositEngine`](../src/main/java/de/xbefund/engine/KositEngine.java) | Prüft über den Dauerbetrieb-Dienst; fällt auf einen Einzelaufruf (`java -jar kosit… -s … -r … -o outDir datei`) zurück, wenn der Dienst nicht startet oder antwortet. Nach `MAX_DAEMON_FAILURES = 2` Fehlern wird der Dienst für die Sitzung nicht mehr versucht. `parse()` liest den KoSIT-Bericht (Namespace `http://www.xoev.de/de/validator/varl/1`): `scenarioMatched`, `assessment/accept` (= akzeptiert), je `validationStepResult/message` ein `Finding` (`val-xsd*` → Bereich „XSD“, `val-sch*` → „Schematron“); Meldungstext ohne `[Regel]`-Präfix, Fundstelle ohne `Q{namespace}`. KoSIT-Level `error`→ERROR, `warning`→WARNING, sonst INFO. |
| [`ServiceDateCheck`](../src/main/java/de/xbefund/engine/ServiceDateCheck.java) | Eigene Prüfung des Leistungsdatums (§ 14 Abs. 4 Nr. 6 UStG), siehe [6.7](#67-eigene-regeln-leistungsdatum). Statisch, ohne Zustand und ohne zusätzliche Abhängigkeit (JDK-DOM und -XPath). |
| [`KositDaemon`](../src/main/java/de/xbefund/engine/KositDaemon.java) | Hält den KoSIT-Validator als Kindprozess (siehe [6.2](#62-kosit-im-dauerbetrieb)). |

### 5.4 `preview` – Rechnungsvorschau

| Klasse | Aufgabe |
|---|---|
| [`InvoiceSource`](../src/main/java/de/xbefund/preview/InvoiceSource.java) | Rechnungs-XML als Bytes: XML-Datei direkt, bei `%PDF-`-Magic das eingebettete XML via `ZUGFeRDImporter`. |
| [`InvoiceParser`](../src/main/java/de/xbefund/preview/InvoiceParser.java) | Erkennt Syntax am Wurzelelement + Namespace (UBL `Invoice`/`CreditNote`, CII `CrossIndustryInvoice`), wählt die Spezifikationen und baut die `InvoiceView`. Enthält Wertetabellen (Rechnungstyp, USt-Kategorie, Zahlungsart) und die Datumsformatierung. Wirft `UnsupportedInvoiceException` für nicht wohlgeformtes XML oder fremde Dokumente. |
| [`Spec`](../src/main/java/de/xbefund/preview/Spec.java) | Deklarative Beschreibung eines Abschnitts: BG-Nummer, Titel, Kontext-XPath, Felder (`F`: BT, Bezeichnung, relativer XPath, `Kind`, `required`/`show`/`right`), optional Detailfelder und `always`. |
| [`UblMapping`](../src/main/java/de/xbefund/preview/UblMapping.java), [`CiiMapping`](../src/main/java/de/xbefund/preview/CiiMapping.java) | Die eigentliche **BT/BG → XPath-Zuordnung** je Syntax (siehe [6.3](#63-rechnungsvorschau-mapping-und-auswertung)). |
| [`InvoiceView`](../src/main/java/de/xbefund/preview/InvoiceView.java) | Syntax-unabhängiges Ergebnis: `syntax`, `number` (BT-1), `kind` (BT-3), `currency` (BT-5), `blocks` (`sealed Block` = `FieldBlock` oder `TableBlock`). `missingMandatory()` sammelt fehlende Pflichtangaben. |
| [`PreviewHtml`](../src/main/java/de/xbefund/preview/PreviewHtml.java) | HTML für das Swing-Textfeld (`HTMLEditorKit`, nur HTML 3.2 + wenige CSS-Regeln, `STYLESHEET`). |
| [`PreviewPdf`](../src/main/java/de/xbefund/preview/PreviewPdf.java) | A4-PDF per XSL-FO und Apache FOP. Schrift Noto Sans (Regular/Bold) wird als Classpath-Ressource gelesen und als Subset eingebettet. Bei Fehlern wird die unvollständige Zieldatei gelöscht. |
| [`Attachments`](../src/main/java/de/xbefund/preview/Attachments.java) | Eingebettete Anhänge (BT-125) aus UBL (`EmbeddedDocumentBinaryObject`) und CII (`AttachmentBinaryObject`); Base64-Dekodierung strikt (Zeilenumbrüche erlaubt). Typerkennung **anhand der Kopfbytes** (PDF, PNG, JPEG, GIF), nicht anhand des deklarierten MIME-Typs. `safeFilename()` bereinigt Namen aus der Rechnung. |

### 5.5 `report` – Ausgaben

| Klasse | Aufgabe |
|---|---|
| [`HtmlReport`](../src/main/java/de/xbefund/report/HtmlReport.java) | Ein eigenständiges HTML-Dokument ohne externe Ressourcen: Urteile (Gesamt, Mustang, KoSIT), Zähler, **Prüfumgebung** (Zeitpunkt, Datei, App-/Mustang-/KoSIT-/Konfigurations-/Regelversionen), Befundtabelle. Alle Texte werden HTML-maskiert. |
| [`PdfReport`](../src/main/java/de/xbefund/report/PdfReport.java) | Derselbe Bericht als A4-PDF per XSL-FO; Seitenrahmen und FOP-Aufruf kommen aus `PreviewPdf` (`openDocument`, `render`). Tabellenkopf auf jeder Seite, überlange Befunde brechen um. Inhaltliche Änderungen immer in `HtmlReport` **und** `PdfReport` nachziehen. |
| [`BatchExport`](../src/main/java/de/xbefund/report/BatchExport.java) | Sammelausgabe: je Rechnung `<Name>_Pruefbericht.pdf` und `<Name>_Vorschau.pdf` in einen Zielordner (siehe [6.5](#65-sammelausgabe)). Prüft nicht erneut, sondern verwendet vorhandene Ergebnisse. |

### 5.6 `update` – Versionsabfrage

[`UpdateCheck`](../src/main/java/de/xbefund/update/UpdateCheck.java) vergleicht die eingesetzten Versionen mit den neuesten: Prüfregeln (`itplr-kosit/validator-configuration-xrechnung`, GitHub „releases/latest“), KoSIT (`itplr-kosit/validator`), Mustang (`maven-metadata.xml` auf Maven Central, Feld `<release>`). Die drei Abfragen laufen parallel (`CompletableFuture`). `compare()` vergleicht nur die **Zahlengruppen** (1.6.3, v2026-08-31, release-2025-07-10). Die Netzschicht ist über das Interface `Source` austauschbar (Tests nutzen eine Attrappe). Details in [12](#12-sicherheit-und-datenschutz).

### 5.7 `ui` – Oberfläche

| Klasse | Aufgabe |
|---|---|
| [`MainWindow`](../src/main/java/de/xbefund/ui/MainWindow.java) (~1070 Zeilen) | Hauptfenster, Menü, Werkzeugleiste, Dateiliste, Reiter, Aktionen, Drag & Drop. Interne Klasse `Entry` hält den Zustand je Datei. |
| [`FindingsTableModel`](../src/main/java/de/xbefund/ui/FindingsTableModel.java) | Tabellenmodell der Befunde (Schwere, Prüfer, Regel, Meldung). |
| [`XmlLineIndex`](../src/main/java/de/xbefund/ui/XmlLineIndex.java) | Ordnet Fundstellen (`/Invoice[1]/AccountingSupplierParty[1]/…`) der Zeile im XML-Text zu (siehe [6.4](#64-sprung-zur-fundstelle)). |
| [`AttachmentsPanel`](../src/main/java/de/xbefund/ui/AttachmentsPanel.java), [`PdfView`](../src/main/java/de/xbefund/ui/PdfView.java) | Reiter „Anhänge“; `PdfView` rendert PDF-Seiten lazy mit PDFBox. |
| [`BatchExportRequest`](../src/main/java/de/xbefund/ui/BatchExportRequest.java), [`InvoiceSelection`](../src/main/java/de/xbefund/ui/InvoiceSelection.java) | Auswahl einfrieren/Ordnerdialog trennen; Auswahl- und Fokusregeln der Dateiliste. |
| [`UpdateDialog`](../src/main/java/de/xbefund/ui/UpdateDialog.java), [`AboutDialog`](../src/main/java/de/xbefund/ui/AboutDialog.java) | Dialoge „Nach Updates suchen…“ und „Über…“. |

---

## 6. Fachlogik im Detail

### 6.1 Urteilslogik und Befund-Normalisierung

Die beiden Prüfer liefern sehr unterschiedliche Daten. `Finding` vereinheitlicht sie:

| Feld | Mustang | KoSIT |
|---|---|---|
| `ruleId` | `item.getID()` | `message@code` |
| `message` | bereinigt (`cleanMessage`) | ohne `[Regel]`-Präfix, Whitespace normalisiert |
| `location` | `cleanLocation` | `simplifyXPath` (entfernt `Q{ns}`) |
| `area` | `item.getPart().name()` (z. B. `pdf`, `fx`, `xr`) | `XSD`, `Schematron` oder die Step-ID |

Zwei Besonderheiten, die in der UI erklärt werden (`MainWindow.hint`):

- **XRechnung:** Maßgeblich ist das KoSIT-Urteil. KoSIT kann eine Datei trotz Fehlermeldungen als „akzeptabel“ bewerten (Bewertung laut KoSIT-Bericht, `assessment/accept`); die UI weist darauf hin.
- **ZUGFeRD/Factur-X (PDF):** Maßgeblich ist das Mustang-Urteil; KoSIT ist für andere Profile als XRechnung/EN 16931 nicht anwendbar.

Das **Gesamturteil** in der Anwendung ist trotzdem die UND-Verknüpfung beider Prüfer (siehe [4](#4-ablauf-einer-prüfung)); die Hinweise dienen der Einordnung abweichender Einzelurteile.

### 6.2 KoSIT im Dauerbetrieb

`KositDaemon` startet beim ersten Aufruf:

```
<java.home>/bin/java -XX:+UseSerialGC -Xmx1g -jar kosit-validator-standalone.jar
     -s config/xrechnung/scenarios.xml -r config/xrechnung
     -D -G -H 127.0.0.1 -P <freier Port> -T 2
```

(`-D` startet den Daemon-Modus, `-G` schaltet dessen GUI ab, `-H`/`-P` setzen Host und Port, `-T` die Zahl der Arbeitsthreads – laut `--help` des eingesetzten Validators.)

- **Port:** `ServerSocket(0)` auf Loopback; der Port wird sofort wieder freigegeben (kleines Zeitfenster bis zum Start des Kindprozesses).
- **Bereitschaft:** Abfrage von `GET /server/health` im 200-ms-Takt, Abbruch nach **60 s**.
- **Prüfung:** `POST http://127.0.0.1:<port>/<Dateiname>` mit dem XML als Body, Timeout **120 s**. HTTP **200** = akzeptabel, **406** = nicht akzeptabel; beides liefert einen Bericht. Jeder andere Status oder ein I/O-Fehler stoppt den Dienst und löst die Ausnahme aus (→ Zähler `daemonFailures` in `KositEngine`).
- **Proxy:** Der HTTP-Client des Dienstes verwendet `NO_PROXY` – die lokale Verbindung läuft nie über einen Firmenproxy.
- **Leerlauf:** Ein Daemon-Thread prüft alle 30 s; ohne Anfrage seit **5 Minuten** (und keine aktive Anfrage) wird der Prozess beendet. Der nächste Aufruf startet ihn neu. Zusätzlich beendet ein Shutdown-Hook den Prozess.
- **Ausgabe:** stdout/stderr des Kindprozesses werden verworfen; stdin wird sofort geschlossen.
- **Nutzen:** Regeln und Saxon werden nicht je Datei neu geladen (Größenordnung 100 ms statt mehrerer Sekunden).

Der **Einzelaufruf-Rückfall** startet je Datei `java -jar kosit… -s … -r … -o <Ausgabeordner> <xml>` (ohne `-Xmx`/GC-Optionen); der Validator fragt stdin ab, daher wird das Pipe-Ende sofort geschlossen. Der Bericht heißt in beiden Fällen `<Dateiname ohne Endung>-report.xml` und liegt in `<Temp>/xbefund-*/kosit/` (beim Dienst schreibt ihn `KositEngine` selbst aus der HTTP-Antwort, beim Einzelaufruf der Validator über `-o`).

### 6.3 Rechnungsvorschau: Mapping und Auswertung

**Pipeline:** XML-Bytes → DOM (namensraumbewusst, `FEATURE_SECURE_PROCESSING`, `disallow-doctype-decl`) → Syntax erkennen → `List<Spec>` aus `UblMapping.specs()` oder `CiiMapping.specs()` → je `Spec` auswerten → `InvoiceView`.

**Auswertung eines `Spec`** (`InvoiceParser.evaluate`):

1. Kontextknoten = Treffer des Kontext-XPath (absolut, z. B. `/*/cac:AccountingSupplierParty/cac:Party`).
2. **Feldabschnitt** (`Spec.fields`): ein `FieldBlock` je Kontextknoten; bei mehreren Treffern wird der Titel nummeriert („Lieferung 1“, „…2“). Ein Abschnitt erscheint nur, wenn mindestens ein Feld einen Wert hat – oder wenn er `always()` ist (Pflichtabschnitt). Fehlt ein Pflichtabschnitt im XML, wird gegen ein leeres Dokument ausgewertet, damit „fehlt“ erscheint.
3. **Tabelle** (`Spec.table`): eine Zeile je Kontextknoten; Pflichtspalten ohne Wert werden in `Row.missing` vermerkt; `details` sind zusätzliche, nur befüllt angezeigte Felder unter der Zeile.
4. **Wertaufbereitung** (`value`): je Feld alle Treffer, Text getrimmt, Leerraum verdichtet, `Kind`-abhängig formatiert, doppelte Werte entfernt, mehrere Werte durch `\n` getrennt.
   - `DATE`: `2026-09-21` (auch mit Zeitzone) und CII‑Format 102 `20260921` → `21.09.2026`
   - `INVOICE_TYPE`, `VAT_CATEGORY`, `PAYMENT_MEANS`: Code + deutsche Bezeichnung (`380 – Handelsrechnung`); unbekannte Codes bleiben unverändert
   - `NOTE_SUBJECT`/`NOTE_TEXT`: UBL-Anmerkung `#CODE#Text` wird in BT-21 und BT-22 zerlegt
5. **Sichtbarkeit:** Ein Feld wird angezeigt, wenn es einen Wert hat, **Pflicht** ist (`required()`, rot „fehlt“) oder `show()` trägt („nicht angegeben“, grau). Alle anderen leeren Felder bleiben ausgeblendet.

**Abschnittsreihenfolge** (UBL und CII übereinstimmend): Rechnungskopf (BG-2) · Anmerkungen (BG-1) · Rechnungszeitraum (BG-14) · Referenzen · Vorangegangene Rechnung (BG-3) · Verkäufer (BG-4) mit Anschrift (BG-5) und Kontakt (BG-6) · Käufer (BG-7/8/9) · Zahlungsempfänger (BG-10) · Steuervertreter (BG-11/12) · Lieferung (BG-13) und Lieferanschrift (BG-15) · Zahlungsanweisung (BG-16) · Nachlässe (BG-20) · Abgaben (BG-21) · Rechnungspositionen (BG-25) · Umsatzsteuer-Aufschlüsselung (BG-23) · Summen (BG-22) · Anlagen (BG-24).

**XPath-Implementierung:** `InvoiceParser.newXPath()` erzwingt die JDK-eigene Implementierung (`com.sun.org.apache.xpath.internal.jaxp.XPathFactoryImpl`) – Saxon (über Mustang auf dem Classpath) würde sich sonst als `XPathFactory` vordrängen und bräuchte eine DOM-Anbindung. Dasselbe gilt für den `TransformerFactory` in `PreviewPdf` und `MainWindow.prettyIfNeeded`. Fällt die JDK-Klasse weg (anderes JDK), wird der Standard verwendet. Kompilierte XPath-Ausdrücke werden je Parser-Instanz zwischengespeichert. Namespace-Präfixe (`cac`, `cbc`, `rsm`, `ram`, `udt`, `qdt`) sind in `InvoiceParser.PREFIXES` fest verdrahtet.

**PDF der Vorschau** (`PreviewPdf`): XSL-FO wird als String gebaut, per Identity-Transformer in den FOP-Handler geleitet. Seitenaufbau A4 mit seitlichen Rändern von 15 mm; Kopfzeile (Rechnungsnummer · Dateiname) und Fuß (Hinweis, Erstellzeit, „Seite x von y“) auf jeder Seite. `esc()` maskiert XML-Zeichen, entfernt Steuerzeichen und fügt in Wörtern mit mehr als 28 Zeichen Zero-Width-Spaces ein, weil FOP Wörter sonst nicht trennt. FOP-Konfiguration entsteht zur Laufzeit als String (`fopConfig()`), `use-cache=false`, keine Systemfonts.

### 6.4 Sprung zur Fundstelle

Beim Auswählen eines Befunds in der Tabelle (`MainWindow.onFindingSelected`) wird die Zeile im XML markiert und in die Mitte des Sichtfensters gescrollt:

1. `XmlLineIndex.build(text)` parst den angezeigten Text einmal per SAX und merkt sich für jeden Elementpfad der Form `/Name[n]/Name[m]/…` die Zeile des **Start-Tags** (lokale Namen, keine Namespaces/Präfixe; `n` ist die Position unter gleichnamigen Geschwistern).
2. `lineFor(location)` zerlegt die Fundstelle nach `/`, ignoriert Attribut- und `text()`-Segmente, normalisiert jedes Segment auf `Name[n]` (fehlender Index = 1) und sucht den **längsten bekannten Pfad**; unbekannte Endsegmente werden schrittweise abgeschnitten, sodass der nächste bekannte Vorfahre gewählt wird.
3. Der Index wird auf dem **angezeigten** Text aufgebaut (nach eventuellem Einrücken), nicht auf den Originalbytes – so stimmen Zeilennummern der Anzeige.

Ist das XML nicht wohlgeformt, bleibt der Index leer oder enthält nur den Teil bis zum Fehler.

### 6.5 Sammelausgabe

Detailliert in [batch-export.md](batch-export.md); hier die technischen Kernpunkte:

- **Auswahl:** `JList` mit `MULTIPLE_INTERVAL_SELECTION`. „Alle geprüften auswählen“ (Strg/⌘+A nur bei Fokus auf der Dateiliste) markiert alle nicht laufenden Einträge, auch ungültige oder fehlgeschlagene. Die Einzelansicht folgt dem **Lead-Eintrag** der Auswahl (`InvoiceSelection.current`).
- **Einfrieren:** `BatchExportRequest.choose` kopiert die Auswahl, bevor der Ordnerdialog erscheint; Abbruch erzeugt nichts.
- **Namensbildung** (`BatchExport.safeBase`): Erweiterung entfernen, NFC-Normalisierung, Steuerzeichen und `<>:"/\|?*` → `_`, Randpunkte/-leerzeichen entfernen, Windows-Gerätenamen (`CON`, `COM1`, …) mit `_` voranstellen, Begrenzung auf **120 UTF-8-Bytes** ohne Codepoints zu zerschneiden; leer → `Rechnung`.
- **Konflikte:** Vorhandene Namen werden NFC-normalisiert und case-insensitiv verglichen; neue Namen werden mit `Files.createFile` (`CREATE_NEW`) **reserviert**, Zähler `_2`, `_3`, … vor der Endung. Bestehende Dateien werden nie überschrieben.
- **Zweistufiges Schreiben:** Der Generator (`PdfReport.write` bzw. `PreviewPdf.write`) schreibt zuerst in eine temporäre Datei `.xbefund-ausgabe-*.tmp` im Zielordner; erst danach wird der Name reserviert und der Inhalt übertragen. So kann die Fehlerbereinigung des PDF-Generators keinen fremden Namen treffen.
- **Fehlerisolation:** Jede Ausgabedatei wird einzeln behandelt; ein Fehler stoppt weder die Rechnung noch die übrigen. Eine Rechnung zählt nur als erfolgreich, wenn **beide** Dateien vorliegen; Teilergebnisse bleiben erhalten.
- Es gibt **keinen zweiten Renderer**: dieselben Generatoren wie bei der Einzelausgabe.
- **Fortschritt:** Rückmeldung je Rechnung an die Statusleiste über `SwingWorker.publish`.

### 6.6 Eingebettete Anhänge

- `Attachments.parse` wird in `MainWindow.run` auf den XML-Bytes aufgerufen; Ergebnis in `Entry.attachments`, die Reiter-Beschriftung zeigt die Anzahl.
- Dekodierung: Whitespace entfernen, dann **strikter** `Base64.getDecoder()` (der MIME-Decoder würde ungültige Zeichen stillschweigend überspringen). Fehler → `error` am `Attachment`, kein Absturz.
- **Typ nur nach Inhalt:** `isPdf()` = beginnt mit `%PDF-`, `isImage()` = PNG-/JPEG-/GIF-Kopf. Der deklarierte `mimeCode` wird nicht vertraut.
- **Extern öffnen** nur für PDF und Bilder. Die Datei kommt in ein neues Temp-Verzeichnis `xbefund-anhang*`, die **Endung folgt dem erkannten Inhalt** (`openFilename`), Löschung per `deleteOnExit`. Andere Typen werden nie ausgeführt, nur gespeichert.
- `safeFilename`: Pfadanteile entfernen (auch `\`), Steuerzeichen und `<>:"|?*` → `_`, Randpunkte/-leerzeichen entfernen, Gerätenamen schützen, auf 120 Zeichen kürzen, leer/`.`/`..` → `Anhang`.
- `PdfView` rendert nur sichtbare Seiten, im Hintergrund, mit LRU-Cache (6 Seiten) und Obergrenze von 40 Mio. Bildpunkten je Seite.

### 6.7 Eigene Regeln: Leistungsdatum

EN 16931 und XRechnung verlangen das Leistungsdatum nicht (BT-72, BT-73/74 sind optional), § 14 Abs. 4 Nr. 6 UStG aber schon. [`ServiceDateCheck.check(Path)`](../src/main/java/de/xbefund/engine/ServiceDateCheck.java) schließt diese Lücke. Es liest das XML namensraumbewusst und ohne DTD (`disallow-doctype-decl`) mit dem JDK; ein nicht lesbares XML oder eine fremde Syntax ergibt keine Befunde (das meldet bereits KoSIT).

- **Syntaxen:** CII (`CrossIndustryInvoice`) und UBL (`Invoice`, `CreditNote`). Die Fundstellen stehen als zwei `Paths`-Konstanten (`CII`, `UBL`) im Code.
- **Als Angabe gelten:** BT-72 (CII `ApplicableHeaderTradeDelivery/ActualDeliverySupplyChainEvent/OccurrenceDateTime`, UBL `cac:Delivery/cbc:ActualDeliveryDate`), BT-73/74 am Kopf, BT-134/135 an mindestens einer Position. Datumsformate: `yyyyMMdd` (CII Format 102) und `yyyy-MM-dd`. BT-7/BT-8 (Steuerdatum) zählen **nicht**.
- **Ergebnis, wenn nichts vorhanden ist** (Regel `UStG-14-4-6`, Bereich `ustg`), in dieser Reihenfolge:

| Bedingung | Schwere |
|---|---|
| Typ 386 (Vorausrechnung) | `INFO` |
| Bruttobetrag (BT-112) ≤ 250 EUR, Betrag wird als Absolutwert verglichen (§ 33 UStDV) | `INFO` |
| Freitext in den Rechnungsnotizen (BT-22) passt auf „Leistung/Lieferung … entspricht/gleich/identisch/= … Rechnungsdatum“ | `WARNING` |
| sonst | `ERROR` |

- **Plausibilität:** Liegen Lieferdatum oder das Ende des Kopf-Zeitraums nach dem Rechnungsdatum, entsteht ein `INFO`-Befund.
- **Urteil:** Die Befunde ändern `ValidationResult.valid` nicht (Entscheidung vom 20.11.2026): „gültig“ bleibt „formal nach EN 16931/XRechnung/ZUGFeRD“; die UStG-Ebene ist zusätzlich.
- **Test:** `ServiceDateCheckTest` (Fälle für CII und UBL, Grenzfall 250,00/250,01 EUR, Vorausrechnung, Freitext, Zeitraum nur an der Position).

---

## 7. Oberfläche

**Aufbau von `MainWindow`:** links die Dateiliste (Standardbreite 260 px, mit Statussymbol `…` läuft / `✔` gültig / `✖` ungültig / `!` Fehler), rechts Kopfbereich (Titel, Format/Profil, Urteils-Badges, Zähler, Hinweistext) und drei Reiter:

| Reiter | Kürzel | Inhalt |
|---|---|---|
| Prüfergebnis | Strg/⌘+1 | Befundtabelle mit Filtern (Schwere, Prüfer, Textsuche), Detailfeld, darunter die XML-Ansicht mit Zeilennummern |
| Rechnungsvorschau | Strg/⌘+2 | HTML-Vorschau (`PreviewHtml`) |
| Anhänge (n) | Strg/⌘+3 | `AttachmentsPanel` |

Weitere Kürzel: Strg/⌘+O Öffnen, Strg/⌘+S Prüfbericht, Strg/⌘+P Vorschau-PDF, Strg/⌘+0 Aufteilung zurücksetzen, F1 Über, Entf entfernt markierte Einträge aus der Liste. Dateien lassen sich per Drag & Drop auf Fenster, Liste, Tabelle, XML-, Detail- und Vorschaufeld ziehen.

**Zustand je Datei (`Entry`):** `result` *oder* `error`; solange beides `null` ist, gilt der Eintrag als `pending()` (Prüfung läuft). Außerdem `xmlRaw`, `xmlText`, `index`, `preview`/`previewError`, `attachments`. Der Worker-Thread schreibt diese Felder, die UI liest sie nach `invokeLater` – die Felder sind **nicht** `volatile`; die Sichtbarkeit ergibt sich aus der `invokeLater`-Übergabe nach dem Schreiben.

**Anzeigeregeln (`show(Entry)`):**
- läuft noch → Platzhalter „Wird geprüft …“;
- Fehler (Ausnahme im Worker) → Meldung im Kopfbereich, keine Vorschau;
- sonst Badges, Zähler, Hinweis, Tabelle, XML, Vorschau (oder `previewError`) und Anhänge; der **erste Fehlerbefund** wird automatisch ausgewählt und im XML angesprungen.

**Filter:** Schwere (Alle / Fehler und Warnungen / Nur Fehler), Prüfer (Alle / Mustang / KoSIT), Freitext über Regel-ID und Meldung. Standardsortierung: Schwere absteigend.

**Buttons und Menüs** spiegeln ihren Zustand per `PropertyChangeListener("enabled")`: Der Prüfbericht ist ab vorliegendem Ergebnis aktiv, „XML speichern“ ab vorliegendem XML, „Vorschau als PDF“ ab vorliegender Vorschau, die Sammelausgabe nur bei nicht leerer Auswahl ohne laufende Prüfung und ohne laufende Sammelausgabe (`batchBusy`).

**Dialoge zum Speichern** (`chooseSaveFile`) merken den letzten Ordner (`lastDir`, nur in der Sitzung), fragen vor dem Überschreiben nach und bieten nach Bericht und Vorschau das Öffnen an. `chooseReportFile` bietet die Dateitypen aus [`ReportFormat`](../src/main/java/de/xbefund/ui/ReportFormat.java) an (PDF vorausgewählt); ein Wechsel tauscht die Endung, eine eingetippte Endung `.pdf`/`.html` hat Vorrang.

**Test-Haken:** Package-private Methoden `horizontalSplit()`, `selectTab(int)`, `scrollPreview(double)` existieren nur für die Snapshot-Hilfsprogramme in `src/test`.

---

## 8. Start, Kommandozeile und Systemeigenschaften

`Main` wertet das **erste** Argument aus:

| Aufruf | Verhalten | Exit-Code |
|---|---|---|
| *(keine)* oder Dateipfade | startet die Oberfläche, übergebene Dateien werden sofort geprüft | – |
| `--cli <datei>…` | Konsolenprüfung (Format, Profil, Urteile, Zähler, Befundliste) | 0 alle gültig · 1 mindestens eine ungültig/nicht lesbar · 2 Aufruf-/Installationsfehler |
| `--versions` | gibt `app=`, `mustang=`, `kosit=`, `config=`, `en16931Schematron=`, `xrechnungSchematron=` aus (wird von `update.ps1` ausgewertet) | 0 |
| `--updates` | Versionsabfrage wie im Dialog | 0 aktuell · 1 Update verfügbar · 2 Abfrage gescheitert |
| `--pdf <rechnung.xml\|pdf> <vorschau.pdf>` | schreibt die Vorschau ohne Oberfläche (Eingabe-PDF: eingebettetes XML) | 0 · 1 Fehler · 2 falsche Argumentzahl |

Ist die Installation unvollständig (`AppPaths.checkInstallation`), meldet die GUI das per Dialog und beendet mit Exit 2; `--cli` schreibt die Meldung auf die Konsole.

**Systemeigenschaften**

| Eigenschaft | Wirkung |
|---|---|
| `-Dxbefund.home=<Pfad>` | Basis für `libs/` und `config/` (Standard: Arbeitsverzeichnis). Wird vom Launcher auf `$APPDIR` gesetzt. |
| `-Dxbefund.trust=windows` | erzwingt für die Update-Abfrage die Windows-Zertifikatsablage (`Windows-ROOT`) |
| `-Dregression.results=<Datei>` | nur Regressionstest: schreibt zusätzlich eine Ergebnistabelle (von `regression-macos.sh` genutzt) |
| `-Dfile.encoding=UTF-8` | vom Launcher und von `XBefund.cmd` gesetzt |
| `java.net.useSystemProxies` | wird von `Main` auf `true` vorbelegt (überschreibbar) |

**Entwicklungsstart:** [`XBefund.cmd`](../XBefund.cmd) startet `javaw` aus `tools\jdk` mit dem Classpath `target\xbefund.jar;target\lib\*` und `-Dxbefund.home=<Repo-Wurzel>`; mit `--cli` läuft es in der Konsole (mit `chcp 65001`, danach `pause`).

---

## 9. Build, Tests und Regression

### 9.1 Bauen

```powershell
# Windows, Repo-Wurzel; JDK 21 in tools\jdk, Maven in tools\maven
$env:JAVA_HOME = "$PWD\tools\jdk"
tools\maven\bin\mvn.cmd package          # kompiliert, testet, kopiert Abhängigkeiten nach target\lib
```

Ergebnis: `target/xbefund.jar` und `target/lib/*.jar`. Maven benötigt beim ersten Lauf Netz (Abhängigkeiten); KoSIT und Prüfregeln liegen im Repository, sodass sonst offline gebaut werden kann.

### 9.2 Automatisierte Tests (JUnit)

Laufen mit `mvn package`/`mvn test`.

| Testklasse | Prüft |
|---|---|
| `AppInfoTest` | Versionsermittlung |
| `InvoiceParserTest` | UBL/CII-Mapping, fehlende Pflichtangaben und Pflichtabschnitte, „nicht angegeben“ für USt-IdNr., Ablehnung fremder Dokumente, Datums-/Codeformatierung, HTML/FO enthalten BT-Nummern und sind wohlgeformt, PDF wird geschrieben, sehr lange Wörter werden getrennt (`src/test/resources/preview/mini-*.xml`) |
| `AttachmentsTest` | UBL- und CII-Anhänge, falscher MIME-Code bei PDF-Inhalt, ungültiges Base64 (Meldung statt Ausnahme), kaputtes XML, Dateinamen können das Verzeichnis nicht verlassen, deklarierter Bildtyp mit fremdem Inhalt, Endung folgt erkanntem Inhalt, Windows-Gerätenamen |
| `PreviewPdfFontTest` | tatsächliche Einbettung von Noto Sans Regular/Bold, Umlaute, €, Griechisch, Kyrillisch |
| `ServiceDateCheckTest` | Leistungsdatum: BT-72, Zeitraum am Kopf und nur an der Position, Betragsgrenze 250 EUR, Vorausrechnung, Freitext-Hinweis, Datum nach Rechnungsdatum, UBL |
| `PeppolCheckTest` | Peppol-Erkennung an BT-24 in UBL und CII, andere Dokumente und kaputtes XML |
| `HtmlReportTest` | der Bericht enthält die Prüfumgebung mit allen Versionen und den Haftungshinweis |
| `PdfReportTest` | Inhalt des PDF-Berichts, 300 Befunde und überlange Texte bleiben vollständig und im Satzspiegel |
| `ReportFormatTest` | Dateityp und Endung im Speichern-Dialog |
| `XmlLineIndexTest` | Fundstelle → Zeile: Position und Präfixe, Rückfall auf Vorfahren, Attribute, kaputtes XML/leere Fundstelle |
| `UpdateCheckTest` | Versionsvergleich (auch Datums-Tags), „alles aktuell“, neuere Versionen, lokal neuer als veröffentlicht, fehlender Release-Vermerk, Ausfall einer einzelnen Quelle, unlesbare Antworten – mit Attrappe als `Source` |
| `BatchExportTest`, `BatchExportSelectionTest` | Namen, Konflikte, Fehlerisolation, Auswahl-/Abbruchlogik |
| `BatchExportIntegrationTest` | UBL, CII, ZUGFeRD-PDF, Rechnung mit PDF-Anhang – **benötigt `samples/`**; ohne diese Daten werden die vier Fälle mit Hinweis ausgelassen |

### 9.3 Regressionstest

Zweck: Nach jedem Update von Regeln, KoSIT oder Mustang sehen, **was sich im Verhalten verändert**.

- Quelle: alle `*.xml` unter `samples/xrechnung-testsuite/src/test/business-cases` sowie alle `*.xml`/`*.pdf` unter `samples/mustang` (ohne `-report.xml` und `.git`).
- Verglichen wird je Datei mit [`regression/baseline.tsv`](../regression/baseline.tsv) (Zeile = `Pfad ⇥ Mustang-Urteil ⇥ KoSIT-Urteil ⇥ Fehler/Warnungen/Hinweise ⇥ sortierte Signatur`). Die Signatur besteht aus `<Quelle>:<Schwere>:<Regel-ID>` mit den Anfangsbuchstaben (Quelle `M`/`K`/`X`, Schwere `I`/`W`/`E`/`F`; `-` = keine Regel-ID). **Meldungstexte gehören bewusst nicht dazu**, damit Textkorrekturen keine Abweichung erzeugen.
- Die erste Zeile der Baseline (`# Mustang … · KoSIT … · Konfiguration …`) hält den Stand fest, gegen den die Referenz erzeugt wurde.
- Ausgabe: `NEU`, `GEÄNDERT` (mit Diff der Urteile, Zähler, weggefallenen/hinzugekommenen Regeln), `FEHLT`; Exit 0 ohne Abweichung, 1 mit Abweichungen, 2 bei fehlender Referenz/Eingabe.
- Zusatzzähler: „Dateiausnahmen“ (unbehandelte Ausnahmen, Wert beginnt mit `FEHLER`) und „fatale Anwendungsbefunde“ (`X:F:`). **Erfolg bedeutet Gleichheit zur Referenz, nicht dass alle Beispiele gültig sind** – die Suite enthält absichtlich fehlerhafte Dateien.
- Parallelität: ein gemeinsamer `InvoiceValidator` (ein KoSIT-Dienst), Pool mit 2 Threads.

| Plattform | Befehl |
|---|---|
| Windows | `packaging\samples.ps1` (Beispieldaten, einmalig) → `packaging\regression.ps1` (Vergleich) bzw. `-Update` (neue Referenz), `-NoBuild` überspringt den Maven-Lauf |
| macOS | Beispieldaten laut [macos-distribution.md](macos-distribution.md) holen, Bundle bauen, dann `bash packaging/regression-macos.sh [Bundle]` – nutzt **Runtime, JARs, KoSIT und Regeln aus dem Bundle**; nur die Testklasse kommt aus `target/test-classes` |

Die Beispielstände sind in `packaging/samples.ps1` festgelegt (mustangproject `dbc2a74e…`, xrechnung-testsuite `1ce1dafff…`). Bei einem bewussten Wechsel dort und in `docs/macos-distribution.md` anpassen und die Referenz neu erzeugen.

### 9.4 Manuelle Hilfsprogramme (`main`-Klassen unter `src/test`)

Nicht Teil der JUnit-Läufe; Aufruf z. B. mit `java -cp target/classes;target/test-classes;target/lib/* <Klasse>`:

| Klasse | Zweck |
|---|---|
| `regression.Regression` | siehe 9.3 |
| `regression.BundleSmoke` | Integrationstest gegen ein gebautes Bundle: prüft Dateien, schreibt Vorschau-PDFs (Befehl in macos-distribution.md) |
| `preview.PreviewSweep` | wendet die Vorschau auf alle Dateien in `samples/` an, meldet lesbare/nicht lesbare/Abstürze |
| `preview.PreviewConsistencyCheck` | vergleicht BT-Werte zwischen UBL- und CII-Fassung gleicher Testrechnungen – Abweichungen deuten auf Mapping-Fehler |
| `preview.CreditNoteCheck` | gibt Kopf, Positionen und Summen einer Rechnung als Text aus |
| `preview.PdfToPng` | rendert PDF-Seiten als PNG (`--fop-config` gibt die FOP-Konfiguration aus) |
| `ui.Snapshot`, `ui.AboutSnapshot`, `ui.UpdateSnapshot`, `ui.SplitCheck` | Screenshot-/Layout-Hilfen für Fenster und Dialoge |

---

## 10. Auslieferung (Windows, macOS)

**Einzige Versionsquelle ist `pom.xml` (`<version>`).** `AppInfo` liest sie zur Laufzeit aus den Maven-Metadaten des JAR, beide Paketierungsskripte lesen sie aus der POM. Für macOS muss sie die Form `MAJOR.MINOR.PATCH` mit `MAJOR > 0` haben (kein `-SNAPSHOT`). Pro Versionsnummer gibt es nur einen veröffentlichten Binärstand; Releases sind per Git-Tag `vX.Y.Z` markiert (bisher `v1.0.1`–`v1.0.3`, `v1.1.0`, `v1.2.0` und `v1.3.0`).

### 10.1 Windows – `packaging\package.ps1`

```powershell
powershell -ExecutionPolicy Bypass -File packaging\package.ps1
```

| Schritt | Aktion |
|---|---|
| 1/5 | `mvn -q -B -DskipTests package` (Tests sind hier übersprungen!), Version aus der POM lesen |
| 2/5 | `jlink` erzeugt `build\windows\runtime` mit den Modulen `java.base, java.compiler, java.desktop, java.logging, java.management, java.naming, java.net.http, java.prefs, java.sql, java.xml, jdk.httpserver, jdk.xml.dom, jdk.unsupported, jdk.zipfs, jdk.crypto.ec, jdk.crypto.mscapi` |
| 3/5 | Haupt-JAR und `target\lib\*.jar` nach `build\windows\input` |
| 4/5 | `jpackage --type app-image` mit `-Dxbefund.home=$APPDIR` und `-Dfile.encoding=UTF-8` |
| 5/5 | **nach** jpackage: `LICENSE`, `NOTICE`, `THIRD-PARTY-NOTICES.md` und `licenses` nach `app`, KoSIT-JAR nach `app\libs`, `config\xrechnung` nach `app\config` |

Das Skript löscht nur `build\windows` und `dist\XBefund` (nicht das macOS-Bundle). Ergebnis: `dist\XBefund\XBefund.exe`. `jdk.crypto.mscapi` ist für den Windows-Zertifikatsspeicher der Update-Abfrage nötig.

### 10.2 macOS – `packaging/package-macos.sh`

Lokaler **Apple-Silicon-Prototyp**, erzeugt nur ein `.app`-Bundle (kein Installer, kein DMG, **keine Signierung/Notarisierung**).

- Voraussetzung: macOS arm64, JDK 21 (ARM64) unter `tools/jdk-mac/Contents/Home` und Maven unter `tools/maven-mac/bin/mvn` (oder `JAVA_HOME`/`MVN` setzen); Maven-Cache in `tools/m2`.
- Läuft mit **Tests** (anders als das Windows-Skript), prüft die POM-Version, erstellt die Runtime (gleiche Module ohne `jdk.crypto.mscapi`), baut mit `jpackage` (`--mac-package-identifier de.xbefund.app`) und kopiert danach KoSIT/Regeln/Lizenz ins Bundle.
- Ziel `dist/macos/XBefund.app` (oder `MAC_DEST`); existiert es schon, bricht das Skript ab.
- **Warum KoSIT erst nach jpackage?** Sonst nähme `jpackage` das KoSIT-JAR in den Haupt-Classpath auf und höbe die beabsichtigte XML-/Saxon-Prozessisolation auf.
- Offene Punkte für eine echte Verteilung (Developer-ID, Hardened Runtime/Entitlements, Notarisierung, Dateizuordnungen, Open-File-Events, Dritt-Lizenzprüfung) stehen in [macos-distribution.md](macos-distribution.md).

### 10.3 Schriften

Noto Sans 2.015 Regular/Bold (SIL OFL 1.1) liegen unverändert in `src/main/resources/fonts/` (Herkunft, SHA-256 und Lizenz dort). FOP liest sie als Classpath-URL und bettet Subsets ein: keine Systemfont-Suche, keine Extraktion. Die Lizenz wird zusätzlich außerhalb des JAR ins Paket kopiert. Abgedeckt sind Latein, Griechisch und Kyrillisch – **nicht CJK**. Die Schrift gilt nur für die erzeugten PDFs; die Swing-Oberfläche und die Darstellung von PDF-Anhängen nutzen weiter System-/PDF-eigene Schriften.

---

## 11. Pflege der Prüfregeln und Bibliotheken

| Baustein | Wo liegt er | Wie wird die Version bestimmt |
|---|---|---|
| XRechnung-Prüfregeln | `config/xrechnung/` (inkl. `scenarios.xml`, XSD/XSL-Ressourcen) | Anzeige aus `scenarios.xml`; der **Release-Tag** steht in `config/xrechnung/RELEASE.txt` (schreibt `update.ps1`; aktuell `v2026-08-31`) |
| KoSIT-Validator | `libs/kosit-validator-standalone.jar` | `app-info.properties` im JAR (Schlüssel `project_version`) |
| Mustang | Maven-Abhängigkeit, `<mustang.version>` in der POM | `pom.properties` der Bibliothek |

**Update-Workflow (Windows, `packaging\update.ps1`):**

| Befehl | Wirkung |
|---|---|
| `packaging\update.ps1` | zeigt eingesetzte und neueste Versionen samt Release-Links; ändert nichts |
| `… -Apply` | Sicherung nach `backup\<Zeitstempel>`, lädt neue Konfiguration/KoSIT-JAR, setzt `mustang.version` in der POM, baut neu (leert dabei `target\lib`, damit keine alten JARs im Classpath bleiben), startet den Regressionstest |
| `… -Apply -Force` | spielt auch ohne neuere Version neu ein |
| `… -SkipRegression` | überspringt den Regressionstest nach dem Update |
| `… -Rollback` | stellt Regeln, KoSIT-JAR und Mustang-Version der letzten Sicherung wieder her und baut neu; die übrige POM bleibt unverändert |

Fehler beim Einspielen lösen automatisch einen Rollback aus. Nach dem Update: **Abweichungen im Regressionsbericht fachlich bewerten**, dann entweder `packaging\regression.ps1 -Update` (neue Referenz übernehmen) und `packaging\package.ps1` oder Rollback. Vor dem Einspielen die Release-Hinweise lesen: Prüfregeln und KoSIT-Validator müssen zusammenpassen.

Das Skript unterscheidet „neu“ nur durch **Ungleichheit** der Versionsstrings, die App (`UpdateCheck`) vergleicht numerisch – beides kann in Randfällen unterschiedlich urteilen (z. B. wenn lokal eine neuere Version als die „neueste“ Veröffentlichung eingesetzt ist: das Skript meldet „NEU“, die App „aktuell“).

---

## 12. Sicherheit und Datenschutz

| Aspekt | Umsetzung |
|---|---|
| **Netzverkehr** | Einziger Netzzugriff ist `UpdateCheck` (Menü *Info → Nach Updates suchen…* bzw. `--updates`), nur auf Knopfdruck. Ziele: `api.github.com` (zwei Repositories) und `repo1.maven.org`. Übertragen wird nur ein `User-Agent: XBefund/<Version>`, **keine** Rechnungsdaten. Timeouts: 6 s Verbindung, 10 s Anfrage. Maven-Build und `update.ps1` greifen separat auf Netz zu, nicht die laufende Anwendung. |
| **Proxy / Zertifikate** | Systemproxy (`java.net.useSystemProxies`). Scheitert die TLS-Prüfung (PKIX/Zertifikatsfehler, typisch bei HTTPS-Inspektion im Firmennetz) und läuft das System unter Windows, wird einmal mit der Windows-Zertifikatsablage wiederholt. `-Dxbefund.trust=windows` erzwingt das. |
| **KoSIT-Dienst** | bindet ausschließlich an `127.0.0.1` auf Zufallsport, Verbindungen ohne Proxy. Jeder lokale Prozess könnte den Port erreichen; der Dienst nimmt nur Prüfanfragen entgegen und wird nach 5 Minuten Leerlauf beendet. |
| **XML-Parser** | Alle selbst erzeugten DOM-/SAX-Parser setzen `FEATURE_SECURE_PROCESSING` und `disallow-doctype-decl` (XXE/Entity-Expansion). Die Wurzelelement-Prüfung in `InvoiceValidator.hasXmlRoot` schaltet DTD und externe Entities per StAX-Property ab. Die Parser von Mustang/KoSIT unterliegen deren eigener Konfiguration. |
| **Dateien aus der Rechnung** | Eingebettete Anhänge werden nie ausgeführt; Öffnen nur für PDF/Bild nach Inhaltserkennung; Dateinamen werden bereinigt (Pfadanteile, Steuer-/Sonderzeichen, Gerätenamen, Länge). |
| **Ausgabedateien** | Sammelausgabe überschreibt nie (CREATE_NEW-Reservierung); Namen werden plattformneutral bereinigt. HTML-Bericht und HTML-Vorschau maskieren alle Werte aus der Rechnung. |
| **Temporäre Dateien** | `xbefund-*` (extrahiertes XML, KoSIT-Berichte) und `xbefund-anhang*` werden beim Beenden gelöscht (best effort; bei hartem Prozessende bleiben sie im Temp-Ordner liegen). Die Sammelausgabe legt ihre Zwischendateien im **Zielordner** an und löscht sie danach. |
| **Lizenz-/Herkunftsnachweis** | Schriften: OFL.txt im JAR und im Paket. Der KoSIT-Validator und die Prüfkonfiguration werden unverändert eingesetzt (`config/** -text`, damit Zeilenenden nicht verändert werden). |

---

## 13. Erweiterungsleitfaden

### 13.1 Ein neues Feld (BT) in der Vorschau ergänzen

1. In [`UblMapping`](../src/main/java/de/xbefund/preview/UblMapping.java) **und** [`CiiMapping`](../src/main/java/de/xbefund/preview/CiiMapping.java) im passenden `Spec` ein `f("BT-xx", "Bezeichnung", "<relativer XPath>")` einfügen. Präfixe stehen in `InvoiceParser.PREFIXES`.
2. Optionen: `.required()` (Pflicht → rotes „fehlt“), `.show()` (immer anzeigen, „nicht angegeben“), `.date()`/`.kind(Kind.…)` für Formatierung, `.right()` (rechtsbündig in Tabellen).
3. Wertetabellen (Codes → Text) liegen in `InvoiceParser`; für eine neue Formatierungsart `Spec.Kind` und `InvoiceParser.format` erweitern.
4. Test in `InvoiceParserTest` ergänzen; mit `PreviewConsistencyCheck` prüfen, dass UBL und CII für dieselbe Rechnung gleiche Werte liefern. `PreviewSweep` zeigt Abstürze über den ganzen Beispielbestand.
5. Anzeige und PDF folgen automatisch (`PreviewHtml`/`PreviewPdf` rendern generisch aus `InvoiceView`).

Neuer Abschnitt: `Spec.fields(...)` bzw. `Spec.table(...)` in der gewünschten Reihenfolge in `specs()` einfügen; für Pflichtabschnitte `.always()`.

### 13.2 Eine weitere Rechnungssyntax unterstützen

`InvoiceParser.parse`: Namespace/Wurzelelement erkennen, neue `…Mapping.specs()` schreiben, `PREFIXES` ergänzen. `Attachments.parse` und `InvoiceValidator` (Format-/Profil-Erkennung kommt von Mustang) prüfen.

### 13.3 Einen dritten Prüfer anbinden

1. `Source` um den neuen Eintrag erweitern.
2. Engine-Klasse analog zu `MustangEngine`/`KositEngine` schreiben, die `List<Finding>` und ein `Verdict` liefert.
3. `InvoiceValidator.validate` um den Schritt erweitern, das Gesamturteil und `ValidationResult` (neues Urteilsfeld) anpassen.
4. UI: Badge, Prüfer-Filter (`sourceFilter`), `HtmlReport.badge`, `PdfReport.badge`, CLI-Ausgabe (`Main.print`) und Regression (`describe`: Anfangsbuchstabe der Quelle muss eindeutig bleiben) nachziehen; Baseline neu erzeugen.

### 13.4 Neue Prüfregeln, neuer KoSIT-Validator, neuer Mustang

Über [`packaging\update.ps1`](#11-pflege-der-prüfregeln-und-bibliotheken) – nicht manuell Dateien austauschen. Neue KoSIT-Versionen können Kommandozeilenoptionen ändern; die in `KositDaemon.ensureRunning` und `KositEngine.validateOneShot` verwendeten Optionen und das Berichtsformat (`parse`) sind die Kopplungsstellen. Neue Mustang-Versionen können die API ändern; Kopplungsstellen sind `MustangEngine` (`ZUGFeRDValidator`, `ValidationContext`, `ValidationResultItem`, `ESeverity`) und `ZUGFeRDImporter` in `InvoiceValidator`/`InvoiceSource`.

### 13.5 Eine weitere eigene Regel ergänzen

Vorbild ist [`ServiceDateCheck`](../src/main/java/de/xbefund/engine/ServiceDateCheck.java): eine statische Klasse im Paket `engine`, die ein XML liest und `List<Finding>` mit `Source.XBEFUND` liefert, jeweils mit eigener `ruleId` und einem `area`-Wert. Aufruf in `InvoiceValidator.validate` nach KoSIT ergänzen. Die Befunde gehen nur ins Urteil ein, wenn man `valid` ausdrücklich ändert. Test analog `ServiceDateCheckTest` mit kleinen XML-Texten und `@TempDir`.

### 13.6 Neue Oberflächenfunktion

Logik in ein eigenes, UI-freies Objekt auslagern (wie `BatchExport`, `Attachments`), in `MainWindow` nur Aktion, Zustand (`updateBatchActions`-Muster) und Anzeige ergänzen. Langlaufende Arbeit gehört in einen `SwingWorker` oder den Worker-Thread, nie auf den EDT.

---

## 14. Bekannte Einschränkungen und technische Schulden

Beim Durchsehen des Quelltextes aufgefallen; keine davon ist ein bekannter Funktionsfehler im Normalbetrieb, einige sind aber Stolpersteine.

| # | Beobachtung | Auswirkung / Hinweis |
|---|---|---|
| 1 | `KositEngine.validateOneShot` liest `process.getInputStream().readAllBytes()` **vor** `waitFor(120 s)`. | Hängt der Kindprozess, ohne seine Ausgabe zu schließen, greift der Timeout nicht. Abhilfe: Ausgabe asynchron lesen oder `waitFor` zuerst. |
| 2 | Die PDF-Erkennung ist uneinheitlich: `InvoiceValidator.isPdf` erkennt `.pdf`-Endung **oder** Magic, `InvoiceSource.isPdf` nur die Magic-Bytes. | Eine `.pdf`-Datei, die tatsächlich XML ist, wird geprüft (Mustang/KoSIT-Pfad „PDF“), aber in der Vorschau als XML gelesen. Selten, aber inkonsistent. |
| 3 | Der freie Port des KoSIT-Dienstes wird per `ServerSocket(0)` ermittelt und freigegeben, bevor der Prozess bindet. | Theoretisches Zeitfenster für Portkonflikte; im Fehlerfall greift der Rückfall auf den Einzelaufruf. |
| 4 | `InvoiceValidator` und `KositDaemon` registrieren jeweils Shutdown-Hooks pro Instanz. | Unkritisch (je Sitzung eine Instanz), aber Tests/Hilfsprogramme, die viele Instanzen bauen, sammeln Hooks an. |
| 5 | Prüfungen laufen nacheinander (Einzel-Thread). Der KoSIT-Dienst hätte 2 Arbeitsthreads. | Durchsatz bei sehr vielen Dateien. Der Regressionstest nutzt deshalb 2 Threads. |
| 6 | Die Sammelausgabe kann eine **laufende** Prüfung nicht ausgeben; Auswahl mit laufenden Einträgen ist gesperrt, „Alle“ lässt sie aus. | Erst nach „Fertig“ ausgeben. |
| 7 | CJK und andere nicht enthaltene Schriftsysteme erscheinen in der Vorschau-PDF nicht. | Weitere OFL-Schriften gezielt ergänzen und testen. |
| 8 | `packaging\package.ps1` baut mit `-DskipTests`; `package-macos.sh` testet. | Vor dem Windows-Release `mvn package` mit Tests separat laufen lassen. |
| 9 | Nur Windows x64 und macOS arm64 sind als Auslieferung vorgesehen. Die Windows-Skripte wurden laut Dokumentation zuletzt statisch geprüft; ein Windows-Lauf der neuen Sammelausgabe ist in [batch-export.md](batch-export.md) ausdrücklich als nicht praktisch ausgeführt vermerkt. | Vor einem Windows-Release manuell testen. |
| 10 | macOS: keine Signierung/Notarisierung, keine Dateizuordnung/Open-File-Events (Dateien über „Rechnungen öffnen…“ laden oder ziehen). | Siehe [macos-distribution.md](macos-distribution.md). |
| 11 | `docs/macos-distribution.md` und `docs/batch-export.md` nennen noch Versionsstand 1.0.1 und Testzahlen (31 bzw. 50). | Historische Nachweise; aktuelle Version steht in der POM, Testzahlen mit `mvn package` prüfen. |
| 12 | Peppol-BIS-Billing-Rechnungen werden nur erkannt, nicht nach den Peppol-Regeln geprüft. | Eigener Prüfer mit Regelausgabe 3.1.0 (Pflicht ab 22.02.2027) für 1.4.0 geplant; vorher Weitergaberecht der Regeldateien bei OpenPeppol klären. |
| 13 | `Entry`-Felder werden vom Worker-Thread geschrieben und vom EDT gelesen, ohne `volatile`/Synchronisation. | Funktioniert, weil die Übergabe über `invokeLater` erfolgt; bei Umbauten (z. B. mehrere Worker) bewusst beibehalten oder absichern. |
| 14 | `ServiceDateCheck` wertet nur Kopf-Notizen (BT-22) für den Freitext-Hinweis aus und erkennt die Formulierung per Muster. BT-7/BT-8 zählen nicht als Leistungsdatum. Befunde ändern das Gesamturteil nicht. Die Regel ist nur an eigenen Testrechnungen erprobt, nicht gegen einen größeren Bestand. | Fehlalarme an echten Rechnungen sammeln; bei Bedarf Fundstellen oder Muster erweitern. |

---

## 15. Glossar

| Begriff | Bedeutung |
|---|---|
| **BT / BG** | Business Term / Business Group: nummerierte Geschäftsbegriffe bzw. -gruppen der EN 16931 (z. B. BT-31 USt-IdNr., BG-25 Rechnungsposition) |
| **EN 16931** | Europäische Norm für das semantische Datenmodell der elektronischen Rechnung |
| **XRechnung** | Deutsche Ausprägung (CIUS) der EN 16931, in UBL oder CII |
| **ZUGFeRD / Factur-X** | Hybridformat: PDF/A-3 mit eingebettetem CII-XML |
| **UBL / CII** | Zwei XML-Syntaxen für die E-Rechnung (OASIS UBL 2.1 bzw. UN/CEFACT Cross Industry Invoice D16B) |
| **KoSIT-Validator** | Referenzvalidator der Koordinierungsstelle für IT-Standards, arbeitet mit Szenarien (`scenarios.xml`), XSD und Schematron |
| **Szenario** | Konfigurationseintrag des KoSIT-Validators, der entscheidet, welche Prüfungen für ein Dokument gelten |
| **Mustang** | Open-Source-Bibliothek (Mustangproject) zum Lesen, Erzeugen und Prüfen von ZUGFeRD/Factur-X |
| **jlink / jpackage** | JDK-Werkzeuge: schlanke Runtime bzw. ausführbares App-Image |
| **FOP / XSL-FO** | Apache FOP erzeugt PDF aus XSL-FO-Dokumenten |
| **BT-125** | Angehängtes Dokument (Binärobjekt) in der Rechnung |
| **EDT** | Swing Event Dispatch Thread |
