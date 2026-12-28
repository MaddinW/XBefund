# macOS-Verteilung: technische Vorbereitung

Stand: 28.12.2026. Lokaler Kandidat 1.3.0, ARM64, Temurin 21.0.13.1.
Die Detailnachweise weiter unten stammen, soweit nicht anders angegeben, vom Kandidaten 1.0.1 (07.11.2026).
Ergebnis: `dist/macos/XBefund.app`. Keine Developer-ID-Signierung,
Notarisierung, Dateizuordnung, Open-File-Integration, DMG-/PKG-Erstellung oder Veröffentlichung.

## Regression vor und nach den Änderungen

| Lauf | Fälle | Referenzübereinstimmung | Abweichungen | Dateiausnahmen | Fatale Anwendungsbefunde |
|---|---:|---:|---:|---:|---:|
| Bestehendes Bundle 0.1.0, vor Änderungen | 206 | 206 | 0 | 0 | 0 |
| Neues Bundle 1.0.1 | 206 | 206 | 0 | 0 | 0 |
| XBefund 1.3.0 (28.12.2026, Referenz aus 1.3.0) | 206 | 206 | 0 | 0 | 0 |

Für 1.0.1 wurden die Referenz `regression/baseline.tsv`, Prüfregeln und Validierungslogik nicht verändert.
Erfolg bedeutet Gleichheit zur gespeicherten Referenz, nicht dass alle Testrechnungen gültig sind.
Die Suite enthält absichtlich kaputte XML-/PDF-Dateien. Eine XML-Parsermeldung zu einer
fehlerhaften Entity tritt auch bei erfolgreicher Regression auf. Sie ist kein neuer
macOS-Laufzeitfehler. Mustang-FATAL-Befunde für kaputte Eingaben sind von technischen
FATAL-Befunden der Anwendung und unbehandelten Dateiausnahmen zu unterscheiden.
Beim ersten Lauf ergibt sich die Fehlerfreiheit auch aus der unveränderten Referenz;
der ergänzte Reporter weist die beiden technischen Zähler im zweiten Lauf explizit aus.

Runtime, sämtliche Produktions-JARs, KoSIT und Regeln stammen aus dem jeweiligen Bundle.
Nur der Regressionstest selbst kommt aus `target/test-classes`; `target/classes` und
`target/lib` stehen nicht im Test-Classpath. Der KoSIT-Kindprozess startet über AppPaths
mit der Bundle-Runtime und lädt Szenarien aus `Contents/app/config/xrechnung`.

Protokolle und Rohdaten (ignorierte Build-Artefakte):

- `target/macos-regression-before.log`: erster Lauf.
- `target/macos-regression.log`, `target/macos-regression-results.tsv`: neuer Lauf.
- `target/macos-package.log`: Bundle-Build einschließlich 31 erfolgreicher JUnit-Fälle.
- `target/macos-smoke.log`: zusätzlicher Integrationstest.
- `target/macos-processes.log`: Launcher-/Kindprozess-Pfade des neuen Bundles.

### Reproduktion

Zuerst die Testdaten laden, sofern noch nicht vorhanden. Die folgenden Stände entsprechen
`packaging/samples.ps1`; bei Änderungen beide Plattformanleitungen gemeinsam pflegen:

```sh
git clone --no-checkout --filter=blob:none https://github.com/ZUGFeRD/mustangproject.git samples/mustang
git -C samples/mustang sparse-checkout set --no-cone /Mustang-CLI/src/test/resources/ /library/src/test/resources/ /validator/src/test/resources/
git -C samples/mustang checkout --detach dbc2a74eea7060a652471a34a1bc12e66097749b
git clone --no-checkout https://github.com/itplr-kosit/xrechnung-testsuite.git samples/xrechnung-testsuite
git -C samples/xrechnung-testsuite checkout --detach 1ce1dafffd035e5ce59a7ab0d3bf44ac14af16c9
```

Nach dem Maven-/Bundle-Build:

```sh
bash packaging/regression-macos.sh
# Optional ein anderes Bundle als erstes Argument angeben.
```

Das Skript verändert die Referenz nicht und gibt einen Fehlerstatus bei Abweichungen zurück.
Die Tests schreiben ausschließlich lokale Ergebnisse und temporäre Arbeitsdateien.

## Plattformneutrale PDF-Schriften

Vorher suchte PreviewPdf Arial unter WINDIR/SystemRoot bzw. C:\Windows\Fonts und
verwendete andernfalls Helvetica. Jetzt enthält das Anwendungs-JAR die unveränderten
statischen Noto-Sans-2.015-TTFs Regular und Bold. FOP liest sie direkt als Classpath-/JAR-URL
und bettet verwendete Glyphen als Subsets ein. Keine Systemfont-Suche, keine Font-Downloads
zur Laufzeit und keine Extraktion in beschreibbare Font-Verzeichnisse.

Beide Betriebssysteme erhalten dieselben Fontdateien und Metriken. Das stabilisiert das
PDF-Schriftbild; alte Arial-/Helvetica-Exporte können andere Umbrüche haben. Eine bitweise
identische PDF wird nicht zugesichert (Zeitstempel und weitere Metadaten können variieren).
Die Swing-Oberfläche und Darstellung originaler PDF-Anhänge wurden nicht umgestellt.

Quelle, SHA256-Prüfsummen und Lizenz stehen unter `src/main/resources/fonts`.
SIL OFL 1.1 erlaubt Weitergabe mit der Anwendung und PDF-Einbettung; Copyright und Lizenz
liegen im JAR sowie zusätzlich außerhalb des JAR im jeweiligen Auslieferungspaket.
Die Schriftdateien wurden nicht verändert. Quelle:
[Noto Sans 2.015](https://github.com/notofonts/latin-greek-cyrillic/releases/tag/NotoSans-v2.015),
[FOP-Fonteinbettung](https://xmlgraphics.apache.org/fop/2.11/fonts.html).

Ein neuer JUnit-Test prüft tatsächliche PDF-Einbettung beider Schnitte und die
Textextraktion von Umlauten, Eurozeichen, Griechisch und Kyrillisch. Alle 31 Tests bestehen.
Zusätzlich wurde die Einbettung aus dem verpackten JAR mit der jlink-Runtime geprüft.
Auch ein JAR-Pfad mit Leerzeichen und `&` wurde mit der Bundle-Runtime erfolgreich exportiert.
CJK und andere nicht enthaltene Schriftsysteme bleiben eine Einschränkung; bei Bedarf
müssen passende weitere OFL-Schriften gezielt ergänzt und getestet werden.

## Gemeinsame Versionierung

`pom.xml` ist die einzige Versionsquelle (derzeit `1.3.0`). AppInfo liest die Version aus den
Maven-Metadaten des gebauten JAR. Windows-jpackage und macOS-jpackage lesen dieselbe POM.
`CFBundleShortVersionString` und `CFBundleVersion` sind nachweislich beide `1.3.0`.
Der macOS-spezifische Override `MAC_APP_VERSION` wurde entfernt.

Die Version liegt oberhalb des ersten lokalen Bundle-Stands 1.0.0; die Wahl ist eine
technische Bereinigung, keine Aussage über eine öffentliche 1.0-Freigabe. Künftige
Auslieferungen erhalten eine monoton steigende numerische MAJOR.MINOR.PATCH-Version
mit MAJOR > 0, z. B. 1.0.2. Keine SNAPSHOT-/Beta-Suffixe im ausgelieferten jpackage-Bundle.
Pro Versionsnummer nur ein veröffentlichter Binärstand; spätere Update-Metadaten sollen
diese gemeinsame Version verwenden. Ein automatischer App-Updater wurde nicht ergänzt;
die bisherige Update-Abfrage betrifft weiterhin Validatoren und Regeln.

Maven erzeugt versionsneutral `target/xbefund.jar`; beide Paketierungsskripte und
der Windows-Entwicklungslauncher verwenden diesen festen Namen. Der Windows-Build löscht
nur seinen eigenen Build-Ordner und `dist/XBefund`, damit ein macOS-Bundle nicht
versehentlich entfernt wird. Die Windows-Skripte wurden hier statisch geprüft, aber nicht
auf Windows ausgeführt.

## Smoke-Test des neuen Bundles

| Eingang | Mustang | KoSIT | Vorschau-PDF | Besonderheit |
|---|---|---|---|---|
| 01.01a-INVOICE_ubl.xml | gültig | gültig | 2 Seiten | UBL/XRechnung |
| 01.01a-INVOICE_uncefact.xml | gültig | gültig | 2 Seiten | CII/XRechnung |
| EN16931_Einfach.pdf | gültig | gültig | 2 Seiten | ZUGFeRD, XML aus PDF extrahiert |
| 03.01a-INVOICE_ubl.xml | gültig | gültig | 3 Seiten | 1 eingebetteter PDF-Anhang |

4/4 Integrationstests erfolgreich, keine technischen Fehler. Alle erzeugten PDFs wurden
mit PDFBox geöffnet, Text und Noto-Einbettung geprüft und gerendert. Der PDF-Anhang wurde
ebenfalls gerendert. Die Vorschauen liegen unter `target/macos-smoke`.

Zusätzlich: Start der neuen App über den Finder, Laden aller vier Dateien über den
Dateidialog, vier grüne Prüfergebnisse, Anzeige des einseitigen PDF-Anhangs und PDF-Export
über die App-Oberfläche erfolgreich. Hierfür liegen unveränderte Kopien der vier
öffentlichen Beispiele unter `target/release-smoke-input`. Der GUI-Export liegt dort als
`04-attachment-Vorschau.pdf`. Der Prozessnachweis zeigt die Runtime sowie Validator und
Prüfregeln ausschließlich aus `dist/macos/XBefund.app` und lokale 127.0.0.1-Listener.

Der ausführbare Diagnosehelfer kann nach `mvn test-compile` wie folgt wiederholt werden:

```sh
dist/macos/XBefund.app/Contents/runtime/Contents/Home/bin/java \
  "-Dxbefund.home=$PWD/dist/macos/XBefund.app/Contents/app" \
  -cp 'dist/macos/XBefund.app/Contents/app/*:target/test-classes' \
  de.xbefund.regression.BundleSmoke target/macos-smoke \
  samples/xrechnung-testsuite/src/test/business-cases/standard/01.01a-INVOICE_ubl.xml \
  samples/xrechnung-testsuite/src/test/business-cases/standard/01.01a-INVOICE_uncefact.xml \
  samples/mustang/library/src/test/resources/EN16931_Einfach.pdf \
  samples/xrechnung-testsuite/src/test/business-cases/standard/03.01a-INVOICE_ubl.xml
```

## ZIP für das GitHub-Release

`packaging/package-macos.sh` signiert das fertige Bundle zum Schluss ad hoc und prüft die
Signatur. Ohne diesen Schritt ist sie durch die nachträglich kopierten Dateien ungültig, und
macOS kann die App nach einem Download als beschädigt melden. Gatekeeper blockiert den ersten
Start trotzdem, bis Nutzer ihn unter „Datenschutz & Sicherheit“ mit „Dennoch öffnen“ freigeben.

```sh
ditto -c -k --norsrc --noextattr --keepParent dist/macos/XBefund.app dist/macos/XBefund-1.3.0-macos-arm64.zip
shasum -a 256 dist/macos/XBefund-1.3.0-macos-arm64.zip
```

Geprüft am 28.12.2026 mit dem entpackten ZIP: Signatur gültig, Regression 206/206,
Smoke-Test 4/4, App startet. Der Download auf einem anderen Mac wurde nicht getestet.

## Spätere Signierung und Notarisierung

Bereits vorhanden: feste Bundle-ID `de.xbefund.app`, gemeinsame numerische Version,
ARM64-Launcher/-Runtime, lokale Ressourcen und Schriftlizenz. Auf diesem Mac sind die
Command Line Tools und `notarytool` vorhanden. Zertifikate und Accountdaten wurden nicht geprüft.

Für den späteren Schritt werden benötigt:

1. Apple Developer Program, Team-ID und ein Developer-ID-Application-Zertifikat samt
   privatem Schlüssel auf dem Build-Mac. Keine Schlüssel ins Repository aufnehmen.
2. Geeignete Notarisierungszugangsdaten, z. B. ein sicher abgelegtes notarytool-Profil.
3. Festgelegte, für Java 21 getestete Hardened-Runtime-/JIT-Entitlements. Launcher,
   Runtime-Binaries und native Bibliotheken verschachtelt korrekt signieren und prüfen;
   insbesondere den Java-Kindprozess und bei Bedarf Jansi-Native-Laden testen.
4. Das Bundle vollständig zusammenstellen, einschließlich KoSIT, Regeln und Lizenzen,
   und erst danach final signieren. Das aktuelle Skript fordert keine Developer-ID-Signatur
   an; technische Ad-hoc-Signaturen des JDK sind kein Verteilungsnachweis.
5. Signierten Kandidaten erneut funktional testen, zur Apple-Prüfung einreichen, Ergebnis
   auswerten, Ticket anheften und Gatekeeper-Verhalten auf einem anderen Mac prüfen.

Apple beschreibt Developer ID und Hardened Runtime als Bestandteile dieses Ablaufs:
[Developer ID](https://developer.apple.com/developer-id/),
[Notarisierung](https://developer.apple.com/documentation/security/notarizing-macos-software-before-distribution).
Diese Schritte wurden nicht ausgeführt. Der jetzige Test beweist deshalb noch nicht die
Lauffähigkeit unter der späteren Hardened-Runtime-Konfiguration oder auf allen Ziel-macOS-Versionen.

Weitere offene Punkte: Windows-Firmenzertifikat-Fallback der optionalen Updateprüfung,
Prüfung weiterer Schriftsysteme, Prüfung auf Windows und anderen unterstützten Macs,
vollständige Drittanbieter-Lizenz-/Abhängigkeitsprüfung und Festlegung der unterstützten
macOS-Versionen. Dateizuordnungen und Open-File-Events bleiben ausdrücklich außerhalb dieses Schritts.

## Geänderte Dateien

- `pom.xml`: gemeinsame Version und fester JAR-Dateiname.
- `src/main/java/de/xbefund/preview/PreviewPdf.java`: mitgelieferte Fonts statt Windows-Suche.
- `src/main/resources/fonts/NotoSans-Regular.ttf`, `NotoSans-Bold.ttf`, `OFL.txt`, `README.md`: Fontdateien, Lizenz, Herkunft und Prüfsummen.
- `src/test/java/de/xbefund/preview/PreviewPdfFontTest.java`: Einbettungs-/Unicode-Test.
- `src/test/java/de/xbefund/regression/Regression.java`: optionale Ergebnistabelle und technische Zähler.
- `src/test/java/de/xbefund/regression/BundleSmoke.java`: wiederholbarer Integrationstest.
- `packaging/package-macos.sh`: POM-Version, Lizenzkopie, optionales separates Ausgabeziel.
- `packaging/regression-macos.sh`: Regression mit Produktionsdateien des Bundles.
- `packaging/package.ps1`: gemeinsame Version, fester JAR-Name, Lizenzkopie und getrennte Bereinigung.
- `XBefund.cmd`: versionsneutraler Entwicklungs-Classpath.
- `README.md` und diese Datei: Bedienung, Entscheidungen, Ergebnisse und Verteilungsvoraussetzungen.

Bereits vor dieser Arbeit vorhandene lokale Änderungen wurden fortgeführt; die unversionierte
Finder-Datei `.DS_Store` wurde nicht bearbeitet. Tools, Testdaten, Logs und Bundles bleiben ignoriert.
