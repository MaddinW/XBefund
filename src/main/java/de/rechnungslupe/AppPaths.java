package de.rechnungslupe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Ermittelt die Orte von Validator-JAR, Prüfkonfiguration und Java-Runtime.
 * Das Programmverzeichnis lässt sich mit -Drechnungslupe.home überschreiben,
 * sonst gilt das aktuelle Arbeitsverzeichnis.
 */
public final class AppPaths {

    private final Path home;

    public AppPaths(Path home) {
        this.home = home.toAbsolutePath().normalize();
    }

    public static AppPaths fromSystem() {
        return new AppPaths(Paths.get(System.getProperty("rechnungslupe.home", ".")));
    }

    public Path home() {
        return home;
    }

    public Path kositJar() {
        return home.resolve("libs").resolve("kosit-validator-standalone.jar");
    }

    public Path xrechnungConfig() {
        return home.resolve("config").resolve("xrechnung");
    }

    public Path scenarios() {
        return xrechnungConfig().resolve("scenarios.xml");
    }

    /** Java der laufenden Runtime; im ausgelieferten Programm ist das die mitgelieferte. */
    public Path javaExecutable() {
        String exe = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
        return Paths.get(System.getProperty("java.home")).resolve("bin").resolve(exe);
    }

    /** Liefert eine Fehlermeldung, wenn Bestandteile fehlen, sonst null. */
    public String checkInstallation() {
        if (!Files.isRegularFile(kositJar())) {
            return "KoSIT-Validator nicht gefunden: " + kositJar();
        }
        if (!Files.isRegularFile(scenarios())) {
            return "XRechnung-Konfiguration nicht gefunden: " + scenarios();
        }
        return null;
    }
}
