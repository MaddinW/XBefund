package de.rechnungslupe.update;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.update.UpdateCheck.Item;
import de.rechnungslupe.update.UpdateCheck.Status;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateCheckTest {

    private static final AppInfo.Versions V =
            new AppInfo.Versions("0.1.0", "2.26.0", "1.6.3", "XRechnung 3.0.2 (Stand 2026-09-02)", "1.3.16", "2.6.0");

    private static UpdateCheck.Source fake(String configTag, String kositTag, String mustang) {
        return url -> {
            if (url.contains("validator-configuration-xrechnung")) {
                return "{\"url\":\"x\",\"tag_name\":\"" + configTag + "\",\"assets\":[{\"name\":\"a\"}]}";
            }
            if (url.contains("itplr-kosit/validator/")) {
                return "{\"tag_name\": \"" + kositTag + "\"}";
            }
            if (url.contains("maven-metadata")) {
                return "<metadata><versioning><latest>" + mustang + "</latest><release>" + mustang
                        + "</release></versioning></metadata>";
            }
            throw new IOException("unerwartet: " + url);
        };
    }

    private static Map<String, Item> byName(List<Item> items) {
        return Map.of(items.get(0).name(), items.get(0), items.get(1).name(), items.get(1), items.get(2).name(), items.get(2));
    }

    @Test
    void allesAktuell() {
        var items = byName(UpdateCheck.run(V, "v2026-08-31", fake("v2026-08-31", "v1.6.3", "2.26.0")));
        assertEquals(Status.CURRENT, items.get("XRechnung-Prüfregeln").status());
        assertEquals(Status.CURRENT, items.get("KoSIT-Validator").status());
        assertEquals(Status.CURRENT, items.get("Mustang").status());
        assertEquals("1.6.3", items.get("KoSIT-Validator").latest());
    }

    @Test
    void erkenntNeuereVersionen() {
        var items = byName(UpdateCheck.run(V, "v2026-08-31", fake("v2027-01-31", "v1.7.0", "2.27.1")));
        assertEquals(Status.UPDATE, items.get("XRechnung-Prüfregeln").status());
        assertEquals(Status.UPDATE, items.get("KoSIT-Validator").status());
        assertEquals(Status.UPDATE, items.get("Mustang").status());
        assertEquals("v2027-01-31", items.get("XRechnung-Prüfregeln").latest());
        assertTrue(items.get("XRechnung-Prüfregeln").url().endsWith("/releases/tag/v2027-01-31"));
    }

    @Test
    void eingesetzterStandNeuerAlsVeroeffentlichungGiltAlsAktuell() {
        var items = byName(UpdateCheck.run(V, "v2026-08-31", fake("release-2025-07-10", "v1.5.0", "2.25.0")));
        assertEquals(Status.CURRENT, items.get("XRechnung-Prüfregeln").status());
        assertEquals(Status.CURRENT, items.get("KoSIT-Validator").status());
        assertEquals(Status.CURRENT, items.get("Mustang").status());
    }

    @Test
    void fehlenderReleaseVermerkIstNichtVergleichbar() {
        var items = byName(UpdateCheck.run(V, "", fake("v2026-08-31", "v1.6.3", "2.26.0")));
        Item config = items.get("XRechnung-Prüfregeln");
        assertEquals(Status.UNKNOWN, config.status());
        assertEquals(V.config(), config.installed());
        assertTrue(config.note().contains("RELEASE.txt"));
        assertEquals(Status.CURRENT, items.get("Mustang").status());
    }

    @Test
    void einAusfallBetrifftNurDieseQuelle() {
        UpdateCheck.Source partly = url -> {
            if (url.contains("maven-metadata")) {
                throw new IOException("Keine Verbindung zu repo1.maven.org (Timeout)");
            }
            return fake("v2026-08-31", "v1.6.3", "2.26.0").get(url);
        };
        var items = byName(UpdateCheck.run(V, "v2026-08-31", partly));
        assertEquals(Status.FAILED, items.get("Mustang").status());
        assertEquals("", items.get("Mustang").latest());
        assertTrue(items.get("Mustang").note().contains("repo1.maven.org"));
        assertEquals("2.26.0", items.get("Mustang").installed());
        assertEquals(Status.CURRENT, items.get("KoSIT-Validator").status());
    }

    @Test
    void unlesbareAntwortenWerdenAlsFehlerGemeldet() {
        var items = byName(UpdateCheck.run(V, "v2026-08-31", url -> "<html>Anmeldung erforderlich</html>"));
        for (Item i : items.values()) {
            assertEquals(Status.FAILED, i.status(), i.name());
            assertTrue(i.note().contains("nicht lesbar"), i.note());
        }
    }

    @Test
    void vergleichtVersionenUndDatumsTags() {
        assertEquals(Status.UPDATE, UpdateCheck.compare("1.6.3", "v1.6.10"));
        assertEquals(Status.UPDATE, UpdateCheck.compare("2.26.0", "2.26.1"));
        assertEquals(Status.UPDATE, UpdateCheck.compare("1.6", "1.6.1"));
        assertEquals(Status.CURRENT, UpdateCheck.compare("1.6.3", "v1.6.3"));
        assertEquals(Status.CURRENT, UpdateCheck.compare("v1.6", "1.6.0"));
        assertEquals(Status.UPDATE, UpdateCheck.compare("release-2025-07-10", "v2026-01-31"));
        assertEquals(Status.CURRENT, UpdateCheck.compare("v2026-08-31", "release-2025-07-10"));
        assertEquals(Status.UNKNOWN, UpdateCheck.compare("unbekannt", "1.0"));
        assertEquals(Status.UNKNOWN, UpdateCheck.compare("1.0", ""));
    }
}
