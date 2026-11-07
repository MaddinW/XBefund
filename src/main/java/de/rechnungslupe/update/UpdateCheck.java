package de.rechnungslupe.update;

import de.rechnungslupe.AppInfo;
import de.rechnungslupe.AppPaths;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertPathBuilderException;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vergleicht die eingesetzten Versionen von XRechnung-Prüfregeln, KoSIT-Validator und Mustang mit
 * den neuesten Veröffentlichungen. Es wird nichts heruntergeladen oder verändert; ins Netz gehen
 * nur die drei Versionsabfragen, keine Rechnungsdaten.
 */
public final class UpdateCheck {

    public enum Status {
        CURRENT("aktuell"),
        UPDATE("neue Version verfügbar"),
        UNKNOWN("nicht vergleichbar"),
        FAILED("Abfrage fehlgeschlagen");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * @param name      Baustein, z. B. "KoSIT-Validator"
     * @param installed eingesetzter Stand
     * @param latest    neueste Veröffentlichung; leer, wenn die Abfrage fehlschlug
     * @param url       Seite mit den Release-Hinweisen
     * @param note      Erläuterung, bei Fehlern die Ursache
     */
    public record Item(String name, String installed, String latest, Status status, String url, String note) {
    }

    /** Liefert den Text einer Adresse; wird in Tests durch eine Attrappe ersetzt. */
    public interface Source {
        String get(String url) throws IOException;
    }

    static final String CONFIG_REPO = "itplr-kosit/validator-configuration-xrechnung";
    static final String KOSIT_REPO = "itplr-kosit/validator";
    static final String MUSTANG_RELEASES = "https://github.com/ZUGFeRD/mustangproject/releases";
    static final String MUSTANG_METADATA = "https://repo1.maven.org/maven2/org/mustangproject/validator/maven-metadata.xml";

    private static final Pattern TAG = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern RELEASE = Pattern.compile("<release>\\s*([^<\\s]+)\\s*</release>");

    private UpdateCheck() {
    }

    /** Fragt alle drei Quellen parallel ab (Wartezeit höchstens eine Zeitüberschreitung, nicht drei). */
    public static List<Item> run(AppInfo.Versions versions, AppPaths paths, String appVersion) {
        return run(versions, installedConfigTag(paths), new HttpSource(appVersion));
    }

    static List<Item> run(AppInfo.Versions v, String configTag, Source source) {
        CompletableFuture<Item> config = CompletableFuture.supplyAsync(() -> checkConfig(v, configTag, source));
        CompletableFuture<Item> kosit = CompletableFuture.supplyAsync(() -> checkKosit(v, source));
        CompletableFuture<Item> mustang = CompletableFuture.supplyAsync(() -> checkMustang(v, source));
        return List.of(config.join(), kosit.join(), mustang.join());
    }

    // ----------------------------------------------------------- die drei Prüfungen

    private static Item checkConfig(AppInfo.Versions v, String installedTag, Source source) {
        String name = "XRechnung-Prüfregeln";
        String installed = installedTag.isEmpty() ? v.config() : installedTag;
        String fallbackUrl = "https://github.com/" + CONFIG_REPO + "/releases";
        try {
            String tag = latestTag(source, CONFIG_REPO);
            String url = "https://github.com/" + CONFIG_REPO + "/releases/tag/" + tag;
            if (installedTag.isEmpty()) {
                return new Item(name, installed, tag, Status.UNKNOWN, url,
                        "Der eingesetzte Stand ist nicht vermerkt (Datei RELEASE.txt in config\\xrechnung fehlt).");
            }
            return new Item(name, installed, tag, compare(installedTag, tag), url, "");
        } catch (IOException e) {
            return failed(name, installed, fallbackUrl, e);
        }
    }

    private static Item checkKosit(AppInfo.Versions v, Source source) {
        String name = "KoSIT-Validator";
        String fallbackUrl = "https://github.com/" + KOSIT_REPO + "/releases";
        try {
            String tag = latestTag(source, KOSIT_REPO);
            return new Item(name, v.kosit(), tag.replaceFirst("^v", ""), compare(v.kosit(), tag),
                    "https://github.com/" + KOSIT_REPO + "/releases/tag/" + tag, "");
        } catch (IOException e) {
            return failed(name, v.kosit(), fallbackUrl, e);
        }
    }

    private static Item checkMustang(AppInfo.Versions v, Source source) {
        String name = "Mustang";
        try {
            Matcher m = RELEASE.matcher(source.get(MUSTANG_METADATA));
            if (!m.find()) {
                throw new IOException("Antwort von Maven Central nicht lesbar");
            }
            String latest = m.group(1);
            return new Item(name, v.mustang(), latest, compare(v.mustang(), latest), MUSTANG_RELEASES, "");
        } catch (IOException e) {
            return failed(name, v.mustang(), MUSTANG_RELEASES, e);
        }
    }

    private static Item failed(String name, String installed, String url, IOException e) {
        return new Item(name, installed, "", Status.FAILED, url, e.getMessage() == null ? e.toString() : e.getMessage());
    }

    private static String latestTag(Source source, String repo) throws IOException {
        Matcher m = TAG.matcher(source.get("https://api.github.com/repos/" + repo + "/releases/latest"));
        if (!m.find()) {
            throw new IOException("Antwort von GitHub nicht lesbar");
        }
        return m.group(1);
    }

    // --------------------------------------------------------------- Vergleich

    /** Vergleicht die Zahlengruppen von Versionen und Datums-Tags (1.6.3, v2026-08-31, release-2025-07-10). */
    static Status compare(String installed, String latest) {
        List<Integer> a = numbers(installed);
        List<Integer> b = numbers(latest);
        if (a.isEmpty() || b.isEmpty()) {
            return Status.UNKNOWN;
        }
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int x = i < a.size() ? a.get(i) : 0;
            int y = i < b.size() ? b.get(i) : 0;
            if (x != y) {
                return y > x ? Status.UPDATE : Status.CURRENT;
            }
        }
        return Status.CURRENT;
    }

    private static List<Integer> numbers(String s) {
        List<Integer> out = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+").matcher(s == null ? "" : s);
        while (m.find()) {
            try {
                out.add(Integer.parseInt(m.group()));
            } catch (NumberFormatException e) {
                return List.of();
            }
        }
        return out;
    }

    /** Vermerkter Release-Stand der Prüfregeln (vom Update-Skript geschrieben); leer, wenn nicht vorhanden. */
    static String installedConfigTag(AppPaths paths) {
        try {
            return Files.readString(paths.xrechnungConfig().resolve("RELEASE.txt"), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------- Netz

    /**
     * Echte Abfrage über HTTPS mit kurzen Zeitüberschreitungen und verständlichen Fehlermeldungen.
     * Vertraut Java dem Zertifikat nicht (typisch in Firmennetzen, die HTTPS mit einem eigenen
     * Zertifikat prüfen), wird einmal mit der Zertifikatsablage von Windows wiederholt.
     * Mit -Drechnungslupe.trust=windows lässt sich das erzwingen.
     */
    static final class HttpSource implements Source {
        private final HttpClient javaClient = newClient(null);
        private HttpClient windowsClient;
        private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
        private final boolean windowsOnly = "windows".equalsIgnoreCase(System.getProperty("rechnungslupe.trust"));
        private final String userAgent;

        HttpSource(String appVersion) {
            this.userAgent = "Rechnungslupe/" + appVersion;
        }

        private static HttpClient newClient(SSLContext ssl) {
            HttpClient.Builder b = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(6))
                    .followRedirects(HttpClient.Redirect.NORMAL);
            if (ssl != null) {
                b.sslContext(ssl);
            }
            return b.build();
        }

        private synchronized HttpClient windowsClient() throws GeneralSecurityException, IOException {
            if (windowsClient == null) {
                KeyStore store = KeyStore.getInstance("Windows-ROOT");
                store.load(null, null);
                TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tmf.init(store);
                SSLContext ctx = SSLContext.getInstance("TLS");
                ctx.init(null, tmf.getTrustManagers(), null);
                windowsClient = newClient(ctx);
            }
            return windowsClient;
        }

        private static boolean isTrustProblem(Throwable e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (t instanceof CertPathBuilderException || t instanceof CertificateException
                        || (t.getMessage() != null && t.getMessage().contains("PKIX"))) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public String get(String url) throws IOException {
            URI uri = URI.create(url);
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/vnd.github+json, application/xml, */*")
                    .build();
            HttpResponse<String> response;
            try {
                try {
                    response = windowsOnly ? send(windowsClient(), request) : send(javaClient, request);
                } catch (IOException e) {
                    if (windowsOnly || !WINDOWS || !isTrustProblem(e)) {
                        throw e;
                    }
                    response = send(windowsClient(), request);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Abfrage abgebrochen");
            } catch (IOException | GeneralSecurityException | RuntimeException e) {
                throw new IOException("Keine Verbindung zu " + uri.getHost() + " (" + reason(e) + ")", e);
            }
            int code = response.statusCode();
            if (code == 403 || code == 429) {
                throw new IOException("Abfragelimit von " + uri.getHost() + " erreicht, bitte später erneut versuchen");
            }
            if (code != 200) {
                throw new IOException(uri.getHost() + " antwortete mit HTTP " + code);
            }
            return response.body();
        }

        private static HttpResponse<String> send(HttpClient client, HttpRequest request) throws IOException, InterruptedException {
            return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }

        private static String reason(Throwable e) {
            Throwable t = e.getCause() != null && e.getMessage() == null ? e.getCause() : e;
            String text = t.getMessage();
            return text == null || text.isBlank() ? t.getClass().getSimpleName() : text;
        }
    }
}
