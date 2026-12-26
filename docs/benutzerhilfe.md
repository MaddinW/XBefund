# XBefund – Benutzerhilfe

XBefund prüft E-Rechnungen (XRechnung, ZUGFeRD/Factur-X) und zeigt, was darin steht. Das Programm ist für den Support gedacht: Eine Rechnung kommt an, und Sie wollen wissen, **ob sie in Ordnung ist, was genau nicht stimmt und wo im XML das Problem liegt**.

Alles läuft auf Ihrem Rechner. Rechnungsdaten werden nicht übertragen. Die einzige Ausnahme, die Update-Abfrage, sendet keine Rechnungsdaten (siehe [Nach Updates suchen](#nach-updates-suchen)).

> **Haftungsausschluss:** Technische Validierung, keine Steuer- oder Rechtsberatung. Alle Ergebnisse ohne Gewähr. Wenden Sie sich im Zweifel an eine Steuerberatung oder Rechtsanwaltskanzlei.

## Inhalt

1. [Start und Rechnungen laden](#1-start-und-rechnungen-laden)
2. [Das Fenster im Überblick](#2-das-fenster-im-überblick)
3. [Prüfergebnis lesen](#3-prüfergebnis-lesen)
4. [Befunde durchsuchen und zur Stelle im XML springen](#4-befunde-durchsuchen-und-zur-stelle-im-xml-springen)
5. [Rechnungsvorschau](#5-rechnungsvorschau)
6. [Eingebettete Anhänge](#6-eingebettete-anhänge)
7. [Ergebnisse speichern und weitergeben](#7-ergebnisse-speichern-und-weitergeben)
8. [Sammelausgabe für mehrere Rechnungen](#8-sammelausgabe-für-mehrere-rechnungen)
9. [Info, Versionen und Updates](#9-info-versionen-und-updates)
10. [Tastenkürzel](#10-tastenkürzel)
11. [Häufige Fragen und Meldungen](#11-häufige-fragen-und-meldungen)
12. [Für die Kommandozeile](#12-für-die-kommandozeile)

---

## 1. Start und Rechnungen laden

**Starten**

- **Windows:** `XBefund.exe` im Ordner `XBefund` starten. Es muss nichts installiert werden, die Java-Laufzeit ist enthalten.
- **macOS:** `XBefund.app` per Doppelklick starten.

**Rechnungen laden** – drei Wege:

1. Dateien aus dem Explorer/Finder **auf das Fenster ziehen** (auch auf Liste, Befundtabelle, XML- oder Vorschaufeld).
2. **Datei → Rechnungen öffnen…** (Strg+O bzw. ⌘O). Im Dialog sind PDF und XML wählbar, mehrere Dateien gleichzeitig möglich.
3. Beim Start unter Windows eine oder mehrere Dateien **auf `XBefund.exe` ziehen**.

Unter macOS gibt es noch keine Dateizuordnung: Rechnungen bitte über „Rechnungen öffnen…“ oder per Ziehen laden.

**Welche Dateien?**

| Datei | Was passiert |
|---|---|
| **XML** (XRechnung als UBL oder CII, auch ZUGFeRD-XML einzeln) | wird direkt geprüft |
| **PDF** mit eingebettetem XML (ZUGFeRD/Factur-X) | die PDF wird geprüft, das eingebettete XML wird herausgezogen und ebenfalls geprüft |
| **PDF ohne Rechnungs-XML** | wird als Fehler gemeldet („kein ZUGFeRD/Factur-X“) |

Die Dateien werden **nacheinander** geprüft. Sie können sofort weitere hinzufügen; die Liste zeigt, welche noch laufen.

---

## 2. Das Fenster im Überblick

```
┌ Werkzeugleiste: Öffnen · Liste leeren │ Bericht · PDF · XML speichern │ Auswählen · Sammelausgabe ┐
├─ Dateien ──┬────────────────────────────────────────────────────────────────────────────────────┤
│ ✔ a.xml    │ Dateiname                                                                          │
│ ✖ b.pdf    │ Format: …   Profil: …                                                              │
│ … c.xml    │ [Gesamt: …] [Mustang: …] [KoSIT: …]  Fehler: n  Warnungen: n  Hinweise: n          │
│            │ Einordnungshinweis                                                                 │
│            │ ┌ Prüfergebnis ┬ Rechnungsvorschau ┬ Anhänge ┐                                    │
│            │ │ Befundtabelle mit Filtern                   │                                    │
│            │ │ Details                                     │                                    │
│            │ │ Rechnungs-XML mit Zeilennummern             │                                    │
└────────────┴─┴─────────────────────────────────────────────┴────────────────────────────────────┘
 Statusleiste
```

**Dateiliste (links)**

| Symbol | Bedeutung |
|---|---|
| `…` (grau) | Prüfung läuft noch |
| `✔` (grün) | gültig |
| `✖` (rot) | ungültig |
| `!` (orange) | die Prüfung selbst ist fehlgeschlagen (technischer Fehler, siehe Hinweistext oben) |

Der Mauszeiger über einem Eintrag zeigt den vollständigen Pfad. Mit **Entf** entfernen Sie markierte Einträge aus der Liste (die Dateien selbst bleiben unberührt), **Liste leeren** entfernt alle. Mit Umschalt bzw. Strg/⌘ lassen sich mehrere Einträge markieren; die Einzelansicht zeigt den zuletzt angeklickten markierten Eintrag.

Die **Trennlinien** zwischen Liste, Befunden und XML lassen sich ziehen. **Ansicht → Aufteilung zurücksetzen** (Strg+0 bzw. ⌘0) stellt die Grundaufteilung wieder her.

---

## 3. Prüfergebnis lesen

### Zwei Prüfer, drei Urteile

XBefund prüft jede Datei mit **zwei unabhängigen Prüfern** und zeigt deren Ergebnis getrennt:

| Prüfer | Prüft | Wofür maßgeblich |
|---|---|---|
| **Mustang** | PDF/A-3, ZUGFeRD/Factur-X-Struktur (bis ZUGFeRD 2.6), EN-16931-Regeln im XML | **ZUGFeRD/Factur-X** |
| **KoSIT** | XML-Schema (XSD) und Schematron-Regeln für **XRechnung** und EN 16931 (UBL und CII) | **XRechnung** |

Daraus entstehen drei farbige Anzeigen oben rechts:

| Anzeige | Bedeutung |
|---|---|
| **Gesamt: gültig** (grün) | kein Prüfer hat die Datei abgelehnt |
| **Gesamt: ungültig** (rot) | mindestens ein Prüfer hat sie abgelehnt |
| **Mustang / KoSIT: gültig** | dieser Prüfer akzeptiert die Datei |
| **Mustang / KoSIT: ungültig** | dieser Prüfer lehnt die Datei ab |
| **… nicht anwendbar** (grau) | dieser Prüfer ist für das Dokument nicht zuständig (zählt nicht gegen die Rechnung) |

Typische Fälle für „KoSIT: nicht anwendbar“: ZUGFeRD-PDF mit einem Profil wie MINIMUM, BASIC WL oder EXTENDED – dafür gibt es keine KoSIT-Prüfung. Ebenso **Peppol-BIS-Billing-Rechnungen**: Der Hinweis `PEPPOL-NICHT-GEPRUEFT` zeigt an, dass die Peppol-Regeln nicht vollständig geprüft wurden; das Gesamturteil beruht dann auf Mustang.

### Welchem Urteil vertrauen?

Ein Hinweistext unter den Anzeigen ordnet das ein:

- **XRechnung:** Maßgeblich ist **KoSIT**. Mustang prüft zusätzlich nach ZUGFeRD-/EN-16931-Regeln und kann bei XRechnung-Extension-Rechnungen abweichen.
- **ZUGFeRD/Factur-X (PDF):** Maßgeblich ist **Mustang**.
- Steht dort, KoSIT habe die Datei trotz Fehlermeldungen als „akzeptabel“ bewertet, dann ist das so im KoSIT-Bericht festgelegt: Die Datei gilt nach KoSIT als annehmbar, obwohl einzelne Meldungen als Fehler eingestuft sind.

### Eigene Prüfung: Leistungsdatum

Zusätzlich zu den beiden Prüfern prüft XBefund selbst, ob die Rechnung ein **Leistungsdatum** enthält (§ 14 Abs. 4 Nr. 6 UStG). Die Europäische Norm EN 16931 und die XRechnung schreiben diese Angabe nicht vor, deshalb meldet KoSIT ihr Fehlen nicht. Die Meldungen erscheinen in der Befundtabelle mit Prüfer **XBefund**, Prüfbereich `ustg` und der Regel **`UStG-14-4-6`**.

Als Angabe gelten das Lieferdatum (BT-72), der Rechnungszeitraum (BT-73/74) und die Leistungszeiträume der Positionen (BT-134/135).

| Fall | Anzeige |
|---|---|
| Keine Angabe, Rechnung über 250 € brutto | **Fehler** |
| Keine Angabe, aber Freitext-Hinweis „Leistungsdatum entspricht Rechnungsdatum“ | **Warnung** (zulässig, aber nicht maschinenlesbar) |
| Keine Angabe, Kleinbetragsrechnung bis 250 € brutto (§ 33 UStDV) | **Hinweis** |
| Keine Angabe, Vorausrechnung/Anzahlung (Typ 386) | **Hinweis** (es genügt der Zeitpunkt der Vereinnahmung) |
| Leistungsdatum oder Zeitraumende liegt nach dem Rechnungsdatum | **Hinweis** (z. B. bei Vorausrechnungen zulässig) |

**Wichtig:** Diese Meldungen ändern das Urteil **Gesamt: gültig/ungültig nicht**. Eine Rechnung kann „gültig“ sein und trotzdem einen Fehler der Regel `UStG-14-4-6` enthalten. „Gültig“ heißt hier: formal korrekt nach EN 16931/XRechnung bzw. ZUGFeRD. Die Prüfung läuft auch bei ZUGFeRD-Profilen, für die KoSIT „nicht anwendbar“ meldet.

### Schweregrade

| Anzeige | Farbe | Bedeutung |
|---|---|---|
| **Hinweis** | blau | zur Information, ändert das Urteil nicht |
| **Warnung** | orange | auffällig, aber nicht ablehnend |
| **Fehler** | rot | Regelverstoß |
| **Schwerer Fehler** | rot | z. B. kaputte Eingabe oder ein Prüfer konnte nicht ausgeführt werden |

Die Zahlen oben („Fehler: … Warnungen: … Hinweise: …“) fassen alles zusammen; „Fehler“ zählt Fehler und schwere Fehler.

### Die Befundtabelle

| Spalte | Inhalt |
|---|---|
| **Schwere** | siehe oben |
| **Prüfer** | Mustang oder KoSIT, mit Prüfbereich (z. B. „KoSIT · Schematron“, „KoSIT · XSD“); **XBefund** steht bei technischen Meldungen der Anwendung selbst und bei den eigenen Regeln (z. B. Leistungsdatum, Bereich `ustg`) |
| **Regel** | Regelkennung, z. B. `BR-DE-15` oder `PEPPOL-EN16931-R001` (kann leer sein) |
| **Meldung** | Beschreibung des Problems |

Standardmäßig steht das Schwerste oben. Ein Klick auf die Spaltenüberschrift ändert die Sortierung. Beim Laden einer Datei wird **der erste Fehler automatisch ausgewählt**.

Unter der Tabelle zeigt das Feld **Details** den vollständigen Text des gewählten Befunds, einschließlich der **Fundstelle** (Pfad im XML). Die Größe des Felds ändern Sie mit dem Trenner zwischen Tabelle und Details; **Ansicht → Aufteilung zurücksetzen** (Strg+0 / ⌘0) stellt die Standardgröße wieder her.

---

## 4. Befunde durchsuchen und zur Stelle im XML springen

**Filter** über der Tabelle:

| Filter | Auswahl |
|---|---|
| **Anzeigen** (Schwere) | Alle Schweregrade · Fehler und Warnungen · Nur Fehler |
| **Prüfer** | Alle Prüfer · Mustang · KoSIT |
| **Suche** | Freitext; durchsucht Regelkennung und Meldung (Groß-/Kleinschreibung egal) |

**Sprung zur Fundstelle:** Wählen Sie einen Befund, dann markiert XBefund die zugehörige **Zeile im XML** (gelb hinterlegt) und scrollt dorthin. Das XML steht mit Zeilennummern im unteren Bereich.

- Ist die genaue Stelle nicht auffindbar, springt die Ansicht zum **nächsten bekannten übergeordneten Element**.
- Ohne Fundstelle (oder bei nicht lesbarem XML) wird nichts markiert.
- Bei einer PDF wird das **eingebettete XML** angezeigt.
- XML, das nur aus ein bis fünf sehr langen Zeilen besteht, wird zur besseren Lesbarkeit **eingerückt dargestellt**. Die Zeilennummern beziehen sich auf diese Darstellung; „XML speichern…“ speichert aber die unveränderten Originaldaten.

---

## 5. Rechnungsvorschau

Der Reiter **Rechnungsvorschau** (Strg+2 bzw. ⌘2) zeigt die Inhalte der Rechnung lesbar an, gegliedert nach der europäischen Norm EN 16931:

- Rechnungskopf, Anmerkungen, Rechnungszeitraum, Referenzen
- Verkäufer, Käufer, Zahlungsempfänger, Steuervertreter (jeweils mit Anschrift und Kontakt)
- Lieferung und Lieferanschrift
- Zahlungsanweisung
- Nachlässe und Abgaben auf Dokumentebene
- Rechnungspositionen (mit Details)
- Umsatzsteuer-Aufschlüsselung, Summen, Anlagen

Die kleinen grauen Nummern sind die **Geschäftsbegriffe (BT)** und **-gruppen (BG)** der EN 16931, zum Beispiel *BT-31 USt-IdNr.* Damit lässt sich eine Fehlermeldung („BT-31 fehlt“) direkt der Stelle in der Vorschau zuordnen. Unterstützt werden **UBL** (Invoice und CreditNote) und **CII**.

**Was die Markierungen bedeuten**

| Anzeige | Bedeutung |
|---|---|
| **fehlt** (rot) | Pflichtangabe der Norm fehlt im XML |
| **nicht angegeben** (grau) | wichtige Angabe (z. B. Verkäuferkennung, USt-IdNr.) ist leer, aber keine Pflichtangabe der Norm |
| Roter Kasten oben | Liste **aller** fehlenden Pflichtangaben mit Anzahl |

Codes werden übersetzt, z. B. „380 – Handelsrechnung“, „S – Normalsatz“ oder „58 – SEPA-Überweisung“. Unbekannte Codes erscheinen unverändert. Datumsangaben stehen als TT.MM.JJJJ.

Die Vorschau hängt **nicht** vom Prüfergebnis ab: Sie erscheint auch bei ungültigen Rechnungen. Sie fehlt nur, wenn das Dokument keine lesbare UBL-/CII-Rechnung ist (dann steht der Grund im Reiter).

**Als PDF speichern:** *Vorschau als PDF…* (Strg+P bzw. ⌘P) erzeugt eine A4-PDF. Das dauert beim ersten Mal einige Sekunden. Die PDF ist eine **Datenvorschau aus dem XML, kein Original-Rechnungsdokument**, das steht auch im Fuß jeder Seite. Sie nutzt eine mitgelieferte Schrift (Latein, Griechisch, Kyrillisch); chinesische, japanische oder koreanische Zeichen werden nicht dargestellt.

---

## 6. Eingebettete Anhänge

Enthält die Rechnung Dateien im XML (BT-125), erscheint der Reiter **Anhänge (n)** (Strg+3 bzw. ⌘3) mit der Anzahl.

- Über **Anhang:** wählen Sie die Datei, die Zeile darunter zeigt Beschreibung, Typ, Größe und bei PDFs die Seitenzahl.
- **PDFs und Bilder** (PNG, JPEG, GIF) werden direkt angezeigt. **Ansicht** (Zoom): Seitenbreite, 75 %, 100 %, 125 %, 150 %, 200 %.
- **Anhang speichern…** sichert die Datei. Der vorgeschlagene Name wird von Pfadanteilen und Sonderzeichen bereinigt.
- **Extern öffnen** übergibt nur **PDF und Bilder** an das Betriebssystem. Andere Dateitypen werden **nie ausgeführt**, nur gespeichert. Geöffnet wird eine temporäre Kopie, die beim Beenden gelöscht wird.
- Welcher Typ vorliegt, entscheidet der **Dateiinhalt**, nicht der in der Rechnung angegebene Typ. Eine als „PDF“ deklarierte Datei, die keine PDF ist, wird deshalb nicht als PDF angezeigt oder geöffnet.

Hinweise im Reiter: „Der Inhalt des Anhangs ist kein gültiges Base64“ oder „Der Anhang ist leer“ bedeuten, dass die Daten in der Rechnung selbst beschädigt sind. „Für diesen Dateityp gibt es keine Ansicht“ heißt: speichern und mit passender Software öffnen.

---

## 7. Ergebnisse speichern und weitergeben

Alle Speicheraktionen finden Sie in der Werkzeugleiste und im Menü **Datei**. Sie beziehen sich auf die **aktuell angezeigte** Rechnung. Der Dialog merkt sich den zuletzt benutzten Ordner und fragt vor dem Überschreiben nach.

| Aktion | Ergebnis | Vorgeschlagener Name | Verfügbar, sobald … |
|---|---|---|---|
| **Prüfbericht speichern…** (Strg+S / ⌘S) | A4-PDF, im Dialog unter **Dateityp** alternativ eine eigenständige HTML-Datei | `<Name>-Pruefbericht.pdf` | die Prüfung abgeschlossen ist |
| **Vorschau als PDF…** (Strg+P / ⌘P) | A4-PDF der Rechnungsvorschau | `<Name>-Vorschau.pdf` | eine Vorschau vorliegt |
| **XML speichern…** | das Rechnungs-XML, bei PDF das eingebettete, **unverändert** | `<Name>.xml` | XML vorliegt |

**PDF oder HTML?** PDF eignet sich zum Weitergeben, Ablegen und Drucken. Aus HTML lassen sich lange Regeltexte und XML-Pfade leichter kopieren. Der Inhalt ist gleich.

Der **Prüfbericht** enthält:

- die Urteile (Gesamt, Mustang, KoSIT) und die Zähler,
- die **Prüfumgebung**: Zeitpunkt, Dateipfad, Version von XBefund, von Mustang, KoSIT, der Prüfkonfiguration und der Regelwerke EN 16931 und XRechnung,
- alle Befunde mit Schwere, Prüfer, Regel, Meldung und Fundstelle,
- den Haftungshinweis.

Damit ist ein Bericht auch später nachvollziehbar („geprüft mit Regelstand …“) und eignet sich zum Anhängen an Support-Tickets. Nach dem Speichern von Bericht oder PDF fragt die Anwendung, ob die Datei gleich geöffnet werden soll.

---

## 8. Sammelausgabe für mehrere Rechnungen

Wenn Sie zu vielen Rechnungen Bericht **und** Vorschau brauchen, geht das in einem Schritt.

1. Mehrere Einträge in der Dateiliste markieren (Umschalt für einen Bereich, Strg bzw. ⌘ für einzelne Einträge) – oder **Alle geprüften auswählen** (Werkzeugleiste oder Datei-Menü; Strg+A/⌘A, wenn die Dateiliste den Fokus hat).
   „Alle geprüften“ umfasst alle **abgeschlossenen** Prüfungen, auch ungültige und fehlgeschlagene. Noch laufende bleiben außen vor.
2. **Sammelausgabe…** wählen. Sie werden **einmal** nach dem Zielordner gefragt; Abbrechen erzeugt nichts. Beim nächsten Mal öffnet der Dialog im übergeordneten Ordner des zuletzt gewählten Ziels.
3. XBefund erzeugt je Rechnung zwei Dateien:
   - `<Quelldateiname>_Pruefbericht.pdf`
   - `<Quelldateiname>_Vorschau.pdf`
4. Eine **Zusammenfassung** nennt, wie viele Rechnungen ausgewählt, vollständig oder unvollständig/fehlgeschlagen waren, mit den Ursachen.

Wichtig zu wissen:

- Die Prüfung wird **nicht wiederholt**; ausgegeben werden die vorhandenen Ergebnisse.
- Die Ausgabe läuft im Hintergrund; der Fortschritt steht in der Statusleiste. Während sie läuft, ist die Sammelausgabe gesperrt.
- **Bestehende Dateien werden nie überschrieben.** Gibt es den Namen schon, wird `_2`, `_3` usw. vor die Endung gesetzt (Groß-/Kleinschreibung zählt dabei nicht).
- Ein Fehler bei einer Datei stoppt die übrigen nicht. Bereits erzeugte Dateien bleiben erhalten. Hat eine Rechnung keine lesbare Vorschau (zum Beispiel ein rechnungsfremdes XML), gibt es zwar den Bericht, aber keine PDF; die Rechnung zählt dann als unvollständig.
- Ungeeignete Zeichen in Dateinamen werden ersetzt, sehr lange Namen gekürzt.

---

## 9. Info, Versionen und Updates

### Über XBefund (F1)

**Info → Über XBefund…** zeigt Version, Versionen von Mustang, KoSIT, Prüfkonfiguration und beiden Regelwerken, Java-Laufzeit, Betriebssystem und Programmordner, außerdem Ersteller, Lizenz, Haftungsausschluss und die Lizenzen der Komponenten. Die vollständige Liste steht in `THIRD-PARTY-NOTICES.md` im Programmordner.
**Versionsinfo kopieren** legt alle Angaben in die Zwischenablage, praktisch für ein Support-Ticket („Mit welchem Regelstand wurde geprüft?“).

### Nach Updates suchen

**Info → Nach Updates suchen…** vergleicht die eingesetzten Versionen von **Prüfregeln**, **KoSIT-Validator** und **Mustang** mit den neuesten Veröffentlichungen.

- Die Abfrage geht an GitHub und Maven Central und überträgt **nur die Frage nach der Versionsnummer**, keine Rechnungsdaten. Sie läuft nur, wenn Sie den Dialog öffnen.
- XBefund **ändert dabei nichts**. Neue Versionen spielen die Betreuer des Programms ein und verteilen eine neue Fassung; XBefund aktualisiert sich nicht selbst.
- Status je Baustein: *aktuell*, *neue Version verfügbar*, *nicht vergleichbar*, *Abfrage fehlgeschlagen*. **Release-Hinweise öffnen** zeigt die Veröffentlichung im Browser, **Erneut prüfen** wiederholt die Abfrage.
- Im Firmennetz wird der in Windows eingestellte **Proxy** verwendet. Scheitert die Verbindung am Firmenzertifikat, versucht die Anwendung es einmal mit der Windows-Zertifikatsablage.

---

## 10. Tastenkürzel

Unter macOS steht ⌘ statt Strg.

| Kürzel | Aktion |
|---|---|
| Strg+O | Rechnungen öffnen |
| Strg+S | Prüfbericht speichern (PDF oder HTML) |
| Strg+P | Vorschau als PDF speichern |
| Strg+1 / Strg+2 / Strg+3 | Reiter Prüfergebnis / Rechnungsvorschau / Anhänge |
| Strg+0 | Aufteilung zurücksetzen |
| Strg+A | alle geprüften Rechnungen auswählen (nur wenn die Dateiliste den Fokus hat) |
| Entf | markierte Einträge aus der Liste entfernen (Dateiliste muss den Fokus haben) |
| F1 | Über XBefund |

---

## 11. Häufige Fragen und Meldungen

**Mustang sagt „gültig“, KoSIT sagt „ungültig“ (oder umgekehrt). Was gilt?**
Bei XRechnung zählt KoSIT, bei ZUGFeRD/Factur-X zählt Mustang (siehe [Welchem Urteil vertrauen?](#welchem-urteil-vertrauen)). Die Gesamtanzeige wird rot, sobald einer der beiden ablehnt; sie kann daher strenger sein als der jeweils maßgebliche Prüfer.

**„Kein KoSIT-Prüfszenario passt zu diesem Dokument.“**
KoSIT kennt nur XRechnung und EN 16931 als UBL oder CII. Bei einer **PDF** ist das ein Hinweis, KoSIT ist dann „nicht anwendbar“ (z. B. ZUGFeRD MINIMUM/BASIC WL/EXTENDED). Bei einer **XML-Datei** ist es ein Fehler: Das Dokument ist keine Rechnung dieser Formate, oder Wurzelelement/Namensraum stimmen nicht.

**„Die PDF enthält kein eingebettetes Rechnungs-XML (kein ZUGFeRD/Factur-X).“**
Es ist eine gewöhnliche PDF-Rechnung ohne maschinenlesbare Daten. Als E-Rechnung ist sie so nicht verwendbar.

**Das Format steht als „kein lesbares XML“.**
Die Datei enthält kein erkennbares XML (z. B. beschädigt oder ein anderes Dokument). Eine Vorschau ist dann nicht möglich.

**„Das XML ist nicht wohlgeformt und kann nicht angezeigt werden.“ / „Kein UBL-Invoice/-CreditNote und keine CII-Rechnung.“**
Für die Vorschau muss das XML fehlerfrei sein und eine UBL-Invoice, UBL-CreditNote oder CII-Rechnung enthalten. Die Prüfung läuft trotzdem und meldet die Fehler.

**„Mustang konnte das Dokument nicht auswerten (interner Fehler …)“.**
Mustang ist bei dieser Datei an etwas Ungewöhnlichem gescheitert, oft an Kodierung oder fehlendem Profil. Das ist selbst ein Befund und sagt etwas über die Datei aus, nicht über Ihre Installation.

**„KoSIT-Validator konnte nicht ausgeführt werden.“**
Die technische Ausführung des KoSIT-Prüfers ist gescheitert. Prüfen Sie, ob der Programmordner vollständig ist (Ordner `libs` und `config`, siehe *Info → Über*). Im Zweifel die Meldung mit der **Versionsinfo** an die Betreuer weitergeben.

**Beim Start erscheint „KoSIT-Validator nicht gefunden“ oder „XRechnung-Konfiguration nicht gefunden“.**
Der Programmordner ist unvollständig oder die Anwendung wurde aus ihrem Ordner herausgelöst. Den kompletten Ordner `XBefund` verwenden.

**Die erste Prüfung dauert länger als die folgenden.**
Beim ersten Prüfen startet XBefund den KoSIT-Prüfer im Hintergrund (nur lokal erreichbar) und lädt die Regeln. Danach dauert eine Prüfung meist nur Bruchteile einer Sekunde. Nach 5 Minuten ohne Prüfung und beim Schließen beendet sich der Hintergrunddienst wieder. Startet er nicht, wird jede Datei einzeln geprüft: langsamer, aber mit gleichem Ergebnis.

**Die Prüfung steht auf „!“ (fehlgeschlagen).**
Es ist ein technischer Fehler aufgetreten; die Ursache steht im Hinweistext oben. Die Datei erneut laden. Hilft das nicht, Meldung und Versionsinfo an die Betreuer geben.

**Warum fehlt ein Wert in der Vorschau, obwohl er im XML steht?**
Die Vorschau zeigt die Angaben der EN 16931. Felder, die darüber hinausgehen (z. B. Erweiterungen) erscheinen dort nicht. Im XML-Bereich sehen Sie immer die vollständigen Originaldaten.

**Die Vorschau-PDF weicht vom Aussehen der Original-PDF ab.**
Das ist gewollt. Die Vorschau stellt die **Daten aus dem XML** dar, nicht das gedruckte Rechnungsbild.

**Die Rechnung ist als gültig markiert. Ist sie damit fachlich richtig?**
Nein. Die Prüfung belegt, dass die Datei den technischen und formalen Regeln entspricht, nicht dass Beträge, Steuersätze oder Leistungsbeschreibung inhaltlich stimmen.

**Wo liegen die Prüfregeln, und wie aktuell sind sie?**
Unter *Info → Über XBefund…* stehen die eingesetzten Stände, mit *Nach Updates suchen…* sehen Sie, ob es Neueres gibt. Im Prüfbericht ist der Regelstand ebenfalls festgehalten.

---

## 12. Für die Kommandozeile

Für Automatisierung oder Fehlersuche gibt es Aufrufe ohne Oberfläche. Unter Windows ruft man dafür die mitgelieferte Java-Laufzeit mit der Klasse `de.xbefund.Main` auf; Details und Entwicklungsaufrufe stehen in der [README](../README.md) und der [Systemdokumentation](system-und-code-dokumentation.md#8-start-kommandozeile-und-systemeigenschaften).

| Option | Wirkung | Exit-Code |
|---|---|---|
| `--cli <datei>…` | prüft die Dateien und gibt Format, Profil, Urteile und alle Befunde als Text aus | 0 alle gültig · 1 mindestens eine ungültig oder nicht lesbar · 2 Aufruf-/Installationsfehler |
| `--pdf <rechnung.xml\|pdf> <vorschau.pdf>` | schreibt die Rechnungsvorschau als PDF | 0 · 1 Fehler · 2 falscher Aufruf |
| `--versions` | gibt die eingesetzten Versionen aus | 0 |
| `--updates` | fragt nach neueren Versionen | 0 aktuell · 1 Update verfügbar · 2 Abfrage gescheitert |
