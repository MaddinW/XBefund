package de.rechnungslupe;

import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppInfoTest {

    @Test
    void liestVersionenAusDenEingesetztenDateien() {
        AppInfo.Versions v = AppInfo.detect(new AppPaths(Paths.get(".")));
        assertTrue(v.mustang().matches("\\d+\\.\\d+\\.\\d+.*"), "Mustang: " + v.mustang());
        assertTrue(v.kosit().matches("\\d+\\.\\d+\\.\\d+.*"), "KoSIT: " + v.kosit());
        assertTrue(v.config().startsWith("XRechnung"), "Konfiguration: " + v.config());
        assertTrue(v.en16931Schematron().matches("\\d+\\.\\d+\\.\\d+.*"), "EN 16931: " + v.en16931Schematron());
        assertTrue(v.xrechnungSchematron().matches("\\d+\\.\\d+\\.\\d+.*"), "XRechnung: " + v.xrechnungSchematron());
    }

    @Test
    void fehlendeDateienErgebenUnbekanntStattAusnahme() {
        AppInfo.Versions v = AppInfo.detect(new AppPaths(Paths.get("gibt-es-nicht")));
        assertEquals("unbekannt", v.kosit());
        assertEquals("unbekannt", v.config());
    }
}
