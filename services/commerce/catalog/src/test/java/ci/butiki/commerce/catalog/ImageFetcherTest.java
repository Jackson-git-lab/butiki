package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Serveur HTTP local du JDK : aucun accès au vrai réseau. L'adresse locale est autorisée par un filtre de test. */
class ImageFetcherTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01, 0x02};

    private HttpServer server;
    private int port;
    private final List<String> hosts = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/ok", ex -> {
            hosts.add(ex.getRequestHeaders().getFirst("Host"));
            ex.getResponseHeaders().add("Content-Type", "image/jpeg");
            ex.sendResponseHeaders(200, JPEG.length);
            ex.getResponseBody().write(JPEG);
            ex.close();
        });
        server.createContext("/chunked", ex -> {
            ex.sendResponseHeaders(200, 0);
            try (var out = ex.getResponseBody()) {
                out.write(JPEG, 0, 3);
                out.flush();
                out.write(JPEG, 3, 3);
            }
        });
        server.createContext("/big", ex -> {
            // Content-Length honnête mais trop grand
            ex.sendResponseHeaders(200, 10_000);
            ex.getResponseBody().write(new byte[10_000]);
            ex.close();
        });
        server.createContext("/menteur", ex -> {
            // Annonce 10 octets puis en envoie bien plus : la limite se lit sur les octets reçus
            ex.sendResponseHeaders(200, 0);
            try (var out = ex.getResponseBody()) {
                for (int i = 0; i < 20; i++) {
                    out.write(new byte[1000]);
                }
            } catch (IOException ignored) {
                // le client a raccroché
            }
        });
        server.createContext("/redirect", ex -> {
            ex.getResponseHeaders().add("Location", "/ok");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/boucle", ex -> {
            ex.getResponseHeaders().add("Location", "/boucle");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/vers-interne", ex -> {
            ex.getResponseHeaders().add("Location", "http://interne.test:" + port + "/ok");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/vers-ftp", ex -> {
            ex.getResponseHeaders().add("Location", "ftp://exemple.test/a.jpg");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/sans-location", ex -> {
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/introuvable", ex -> {
            ex.sendResponseHeaders(404, -1);
            ex.close();
        });
        server.createContext("/gzip", ex -> {
            ex.getResponseHeaders().add("Content-Encoding", "gzip");
            ex.sendResponseHeaders(200, 3);
            ex.getResponseBody().write(new byte[3]);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    /** Autorise la boucle locale (le serveur de test) et le port du serveur ; le reste suit la vraie règle. */
    private ImageFetcher fetcher(ImageFetcher.Resolver resolver, ImportImageProperties properties) {
        return new ImageFetcher(properties, resolver, a -> a.isLoopbackAddress() || ImageAddresses.isPublic(a));
    }

    private ImportImageProperties properties(long maxBytes, int maxRedirects, Duration read, Duration total) {
        return properties(maxBytes, maxRedirects, read, total, port);
    }

    private ImportImageProperties properties(
            long maxBytes, int maxRedirects, Duration read, Duration total, int allowedPort) {
        var d = ImportImageProperties.defaults();
        return new ImportImageProperties(
                true,
                true,
                List.of(),
                maxBytes,
                Duration.ofSeconds(1),
                read,
                total,
                maxRedirects,
                d.maxPerProduct(),
                d.maxPerImport(),
                d.concurrency(),
                List.of(allowedPort));
    }

    private ImportImageProperties properties() {
        return properties(1000, 3, Duration.ofSeconds(10), Duration.ofSeconds(30));
    }

    private ImageFetcher.Resolver local() {
        return host -> new InetAddress[] {InetAddress.getLoopbackAddress()};
    }

    private String url(String path) {
        return "http://exemple.test:" + port + path;
    }

    @Test
    void blocksNonStandardPortsBeforeAnyConnection() {
        var standardPortsOnly = properties(1000, 3, Duration.ofSeconds(10), Duration.ofSeconds(30), 80);

        assertThatThrownBy(() -> fetcher(local(), standardPortsOnly).fetch(url("/ok")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-blocked"));
    }

    @Test
    void refusesInternalResolutionWithTheRealRule() {
        var fetcher = new ImageFetcher(properties(), local(), ImageAddresses::isPublic);

        assertThatThrownBy(() -> fetcher.fetch(url("/ok")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-blocked"));
    }

    @Test
    void refusesAHostWhenAnyOfItsAddressesIsInternal() {
        var fetcher = new ImageFetcher(
                properties(),
                host -> new InetAddress[] {address("93.184.216.34"), address("10.0.0.5")},
                ImageAddresses::isPublic);

        assertThatThrownBy(() -> fetcher.fetch(url("/ok")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-blocked"));
    }

    @Test
    void unknownHostIsUnreachable() {
        var fetcher = fetcher(
                host -> {
                    throw new UnknownHostException(host);
                },
                properties());

        assertThatThrownBy(() -> fetcher.fetch(url("/ok")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
    }

    private static InetAddress address(String literal) {
        try {
            return InetAddress.getByName(literal);
        } catch (UnknownHostException e) {
            throw new AssertionError(e);
        }
    }

    private ImageFetcher open(ImportImageProperties properties, ImageFetcher.Resolver resolver) {
        return fetcher(resolver, properties);
    }

    @Test
    void downloadsAnImageAndSendsTheHostName() {
        byte[] body = open(properties(), local()).fetch(url("/ok"));

        assertThat(body).isEqualTo(JPEG);
        assertThat(hosts).containsExactly("exemple.test:" + port);
    }

    @Test
    void readsChunkedBodies() {
        assertThat(open(properties(), local()).fetch(url("/chunked"))).isEqualTo(JPEG);
    }

    @Test
    void refusesWhenContentLengthIsTooBig() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/big")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-too-large"));
    }

    @Test
    void stopsReadingAsSoonAsTheLimitIsExceededWhateverTheHeadersSay() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/menteur")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-too-large"));
    }

    @Test
    void followsRedirectsWithinTheLimit() {
        assertThat(open(properties(), local()).fetch(url("/redirect"))).isEqualTo(JPEG);
    }

    @Test
    void stopsRedirectLoops() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/boucle")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
    }

    @Test
    void refusesMoreRedirectsThanAllowed() {
        var strict = properties(1000, 0, Duration.ofSeconds(10), Duration.ofSeconds(30));

        assertThatThrownBy(() -> open(strict, local()).fetch(url("/redirect")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
    }

    @Test
    void validatesEveryHopOfARedirect() {
        // Le saut vers « interne.test » se résout sur une adresse privée : refusé, même si le premier saut était sûr.
        var resolver = (ImageFetcher.Resolver) host -> host.equals("interne.test")
                ? new InetAddress[] {address("10.0.0.7")}
                : new InetAddress[] {InetAddress.getLoopbackAddress()};

        assertThatThrownBy(() -> open(properties(), resolver).fetch(url("/vers-interne")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-blocked"));
    }

    @Test
    void refusesRedirectsToOtherSchemes() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/vers-ftp")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-blocked"));
    }

    @Test
    void refusesARedirectWithoutLocation() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/sans-location")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
    }

    @Test
    void errorStatusesAreUnreachableWithoutDetail() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/introuvable")))
                .isInstanceOfSatisfying(ImageFailure.class, e -> {
                    assertThat(e.code()).isEqualTo("image-unreachable");
                    assertThat(e.getMessage()).doesNotContain("404", "exemple");
                });
    }

    @Test
    void refusesCompressedResponses() {
        assertThatThrownBy(() -> open(properties(), local()).fetch(url("/gzip")))
                .isInstanceOfSatisfying(
                        ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-invalid"));
    }

    @Test
    void connectsToTheValidatedAddressWithoutResolvingAgain() {
        // Un « DNS rebinding » répondrait une adresse sûre à la première résolution et une adresse interne à la
        // suivante : la connexion doit se faire sur la première, avec une seule résolution par saut.
        var calls = new AtomicInteger();
        ImageFetcher.Resolver rebinding = host -> calls.incrementAndGet() == 1
                ? new InetAddress[] {InetAddress.getLoopbackAddress()}
                : new InetAddress[] {address("10.0.0.9")};

        assertThat(open(properties(), rebinding).fetch(url("/ok"))).isEqualTo(JPEG);
        assertThat(calls).hasValue(1);
    }

    @Test
    void aSecondAddressIsTriedWhenTheFirstRefusesTheConnection() {
        // Rien n'écoute sur 127.0.0.2 pour ce port : la connexion échoue, la suivante réussit.
        ImageFetcher.Resolver two = host -> new InetAddress[] {address("127.0.0.2"), InetAddress.getLoopbackAddress()};

        assertThat(open(properties(), two).fetch(url("/ok"))).isEqualTo(JPEG);
    }

    @Test
    void givesUpOnAServerThatNeverAnswers() throws IOException {
        try (var silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var props = properties(1000, 3, Duration.ofMillis(300), Duration.ofSeconds(2), silent.getLocalPort());
            var fetcher = fetcher(local(), props);
            long start = System.nanoTime();

            assertThatThrownBy(() -> fetcher.fetch("http://exemple.test:" + silent.getLocalPort() + "/x"))
                    .isInstanceOfSatisfying(
                            ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        }
    }

    @Test
    void givesUpOnAServerThatDripsBytesForever() throws Exception {
        try (var slow = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var done = new AtomicInteger();
            var thread = Thread.ofVirtual().start(() -> {
                try (Socket s = slow.accept()) {
                    OutputStream out = s.getOutputStream();
                    out.write("HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    for (int i = 0; i < 100 && done.get() == 0; i++) {
                        out.write(1);
                        out.flush();
                        Thread.sleep(100);
                    }
                } catch (Exception ignored) {
                    // le client a raccroché
                }
            });
            var props = properties(1000, 3, Duration.ofSeconds(1), Duration.ofMillis(700), slow.getLocalPort());
            var fetcher = fetcher(local(), props);

            assertThatThrownBy(() -> fetcher.fetch("http://exemple.test:" + slow.getLocalPort() + "/x"))
                    .isInstanceOfSatisfying(
                            ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
            done.set(1);
            thread.join(2000);
        }
    }

    @Test
    void rejectsGarbageResponses() throws Exception {
        try (var odd = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var thread = Thread.ofVirtual().start(() -> {
                try (Socket s = odd.accept()) {
                    s.getOutputStream().write("pas du http\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                } catch (IOException ignored) {
                    // fin
                }
            });
            var fetcher = fetcher(
                    local(), properties(1000, 3, Duration.ofSeconds(10), Duration.ofSeconds(30), odd.getLocalPort()));

            assertThatThrownBy(() -> fetcher.fetch("http://exemple.test:" + odd.getLocalPort() + "/x"))
                    .isInstanceOfSatisfying(
                            ImageFailure.class, e -> assertThat(e.code()).isEqualTo("image-unreachable"));
            thread.join(2000);
        }
    }
}
