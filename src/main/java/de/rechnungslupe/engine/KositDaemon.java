package de.rechnungslupe.engine;

import de.rechnungslupe.AppPaths;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hält den KoSIT-Validator im Dauerbetrieb (nur auf 127.0.0.1), damit Regelwerk und Saxon nicht
 * für jede Datei neu geladen werden. Der Dienst startet bei der ersten Anfrage und beendet sich
 * nach einigen Minuten Leerlauf, um keinen Arbeitsspeicher zu belegen.
 */
final class KositDaemon {

    private static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);
    private static final Duration IDLE_TIMEOUT = Duration.ofMinutes(5);
    private static final int WORKER_THREADS = 2;

    private final AppPaths paths;
    // Nur Verbindungen zu 127.0.0.1: niemals über einen (Firmen-)Proxy
    private final HttpClient http = HttpClient.newBuilder()
            .proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final AtomicInteger active = new AtomicInteger();
    private volatile long lastUse = System.nanoTime();

    private Process process;
    private int port;
    private ScheduledExecutorService idleWatcher;
    private boolean hookRegistered;

    KositDaemon(AppPaths paths) {
        this.paths = paths;
    }

    /** Sendet die Datei an den Dienst und liefert den XML-Bericht (HTTP 200 akzeptabel, 406 nicht akzeptabel). */
    byte[] validate(Path xml) throws IOException, InterruptedException {
        active.incrementAndGet();
        try {
            int p = ensureRunning();
            lastUse = System.nanoTime();
            String name = URLEncoder.encode(xml.getFileName().toString(), StandardCharsets.UTF_8).replace("+", "%20");
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + p + "/" + name))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", "application/xml")
                    .POST(HttpRequest.BodyPublishers.ofFile(xml))
                    .build();
            HttpResponse<byte[]> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            } catch (IOException e) {
                stop();
                throw e;
            }
            if (response.statusCode() != 200 && response.statusCode() != 406) {
                stop();
                throw new IOException("KoSIT-Dienst antwortete mit HTTP " + response.statusCode());
            }
            return response.body();
        } finally {
            lastUse = System.nanoTime();
            active.decrementAndGet();
        }
    }

    private synchronized int ensureRunning() throws IOException, InterruptedException {
        if (process != null && process.isAlive()) {
            return port;
        }
        stop();
        port = freePort();
        List<String> cmd = List.of(
                paths.javaExecutable().toString(),
                "-XX:+UseSerialGC", "-Xmx1g",
                "-jar", paths.kositJar().toString(),
                "-s", paths.scenarios().toString(),
                "-r", paths.xrechnungConfig().toString(),
                "-D", "-G", "-H", "127.0.0.1", "-P", String.valueOf(port), "-T", String.valueOf(WORKER_THREADS));
        process = new ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        process.getOutputStream().close();
        registerHooks();

        long deadline = System.nanoTime() + STARTUP_TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            if (!process.isAlive()) {
                throw new IOException("KoSIT-Dienst wurde sofort beendet (Exit " + process.exitValue() + ")");
            }
            try {
                HttpResponse<Void> r = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/server/health"))
                        .timeout(Duration.ofSeconds(2)).build(), HttpResponse.BodyHandlers.discarding());
                if (r.statusCode() == 200) {
                    return port;
                }
            } catch (IOException notYet) {
                // Dienst startet noch
            }
            Thread.sleep(200);
        }
        stop();
        throw new IOException("KoSIT-Dienst ist nach " + STARTUP_TIMEOUT.toSeconds() + " s nicht bereit");
    }

    private void registerHooks() {
        if (!hookRegistered) {
            hookRegistered = true;
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "kosit-dienst-beenden"));
            idleWatcher = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "kosit-leerlauf");
                t.setDaemon(true);
                return t;
            });
            idleWatcher.scheduleWithFixedDelay(this::stopIfIdle, 30, 30, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    private void stopIfIdle() {
        boolean idle = System.nanoTime() - lastUse > IDLE_TIMEOUT.toNanos();
        if (idle && active.get() == 0) {
            stop();
        }
    }

    synchronized void stop() {
        if (process != null) {
            process.destroy();
            process = null;
        }
    }

    private static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }
}
