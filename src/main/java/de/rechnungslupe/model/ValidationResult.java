package de.rechnungslupe.model;

import java.nio.file.Path;
import java.util.List;

/**
 * Gesamtergebnis für eine Datei.
 *
 * @param file          geprüfte Datei
 * @param format        erkanntes Format, z. B. "PDF mit eingebettetem XML (CII)" oder "UBL"
 * @param profile       erkanntes Profil, z. B. "EN16931" oder "XRECHNUNG"; kann leer sein
 * @param valid         gültig, wenn jeder anwendbare Prüfer die Datei akzeptiert
 * @param mustang       Urteil von Mustang (PDF/A-3, ZUGFeRD/Factur-X, XML-Regeln)
 * @param kosit         Urteil des KoSIT-Validators (XRechnung/EN 16931); bei ZUGFeRD-Profilen
 *                      ohne KoSIT-Szenario NOT_APPLICABLE
 * @param extractedXml  aus einer PDF extrahiertes XML; sonst null
 * @param kositReport   Pfad zum XML-Bericht des KoSIT-Validators; sonst null
 * @param mustangReport XML-Bericht von Mustang; sonst null
 */
public record ValidationResult(
        Path file,
        String format,
        String profile,
        boolean valid,
        Verdict mustang,
        Verdict kosit,
        List<Finding> findings,
        Path extractedXml,
        Path kositReport,
        String mustangReport) {

    public long count(Severity severity) {
        return findings.stream().filter(f -> f.severity() == severity).count();
    }
}
