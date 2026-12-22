package ci.butiki.commerce.catalog;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Télécharge une image à une adresse fournie par un utilisateur, sans jamais atteindre le réseau interne :
 *
 * <ul>
 *   <li>le nom est résolu ici, chaque adresse obtenue doit être publique, et la connexion se fait sur ces adresses
 *       déjà vérifiées (pas de seconde résolution, donc pas de « DNS rebinding ») ;
 *   <li>les redirections sont suivies à la main, avec la même vérification à chaque saut ;
 *   <li>la taille est comptée sur les octets lus, jamais sur {@code Content-Length} ;
 *   <li>délais de connexion, de lecture et durée totale bornés.
 * </ul>
 *
 * Le client HTTP est volontairement minimal (GET, HTTP/1.1, pas de compression) : c'est ce qui permet d'imposer
 * l'adresse de connexion tout en gardant le nom pour {@code Host} et pour la vérification du certificat.
 */
final class ImageFetcher {

    /** Résolution d'un nom ; remplaçable dans les tests. */
    interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static final int MAX_LINE = 8192;
    private static final int MAX_HEADERS = 100;

    private final ImportImageProperties properties;
    private final Resolver resolver;
    private final Predicate<InetAddress> allowed;
    private final SSLSocketFactory tls;

    ImageFetcher(ImportImageProperties properties) {
        this(properties, InetAddress::getAllByName, ImageAddresses::isPublic);
    }

    ImageFetcher(ImportImageProperties properties, Resolver resolver, Predicate<InetAddress> allowed) {
        this.properties = properties;
        this.resolver = resolver;
        this.allowed = allowed;
        this.tls = (SSLSocketFactory) SSLSocketFactory.getDefault();
    }

    /** @throws ImageFailure avec un code générique */
    byte[] fetch(String url) {
        long deadline = System.nanoTime() + properties.totalTimeout().toNanos();
        var target = ImageUrls.parse(url, properties);
        for (int hop = 0; ; hop++) {
            Response response = request(target, deadline);
            if (response.location == null) {
                return response.body;
            }
            if (hop >= properties.maxRedirects()) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
            try {
                target = ImageUrls.parse(target.uri().resolve(response.location), properties);
            } catch (IllegalArgumentException e) {
                throw new ImageFailure(ImageFailure.INVALID);
            }
        }
    }

    /** Corps de la réponse, ou adresse de redirection. */
    private record Response(byte[] body, String location) {}

    private Response request(ImageUrls.Target target, long deadline) {
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(target.host());
        } catch (UnknownHostException | RuntimeException e) {
            throw new ImageFailure(ImageFailure.UNREACHABLE);
        }
        if (addresses == null || addresses.length == 0) {
            throw new ImageFailure(ImageFailure.UNREACHABLE);
        }
        for (InetAddress address : addresses) {
            if (!allowed.test(address)) {
                throw new ImageFailure(ImageFailure.BLOCKED);
            }
        }
        for (InetAddress address : addresses) {
            Socket socket = connect(address, target, deadline);
            if (socket == null) {
                continue;
            }
            try (socket) {
                return exchange(socket, target, deadline);
            } catch (IOException e) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
        }
        throw new ImageFailure(ImageFailure.UNREACHABLE);
    }

    /** Connexion à l'adresse vérifiée (jamais au nom) ; {@code null} si elle échoue. */
    private Socket connect(InetAddress address, ImageUrls.Target target, long deadline) {
        Socket plain = new Socket();
        try {
            plain.connect(
                    new InetSocketAddress(address, target.port()), (int) millis(properties.connectTimeout(), deadline));
            plain.setSoTimeout((int) millis(properties.readTimeout(), deadline));
            if (!target.https()) {
                return plain;
            }
            SSLSocket secure = (SSLSocket) tls.createSocket(plain, target.host(), target.port(), true);
            SSLParameters parameters = secure.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            if (!target.host().contains(":") && !target.host().matches("[0-9.]+")) {
                parameters.setServerNames(List.of(new SNIHostName(target.host())));
            }
            secure.setSSLParameters(parameters);
            secure.startHandshake();
            return secure;
        } catch (IOException | RuntimeException e) {
            try {
                plain.close();
            } catch (IOException ignored) {
                // déjà en échec
            }
            return null;
        }
    }

    private Response exchange(Socket socket, ImageUrls.Target target, long deadline) throws IOException {
        String request = "GET " + target.path() + " HTTP/1.1\r\n"
                + "Host: " + target.hostHeader() + "\r\n"
                + "User-Agent: Butiki-import\r\n"
                + "Accept: image/jpeg, image/png, image/webp\r\n"
                + "Accept-Encoding: identity\r\n"
                + "Connection: close\r\n\r\n";
        socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().flush();
        var in = new Reader(
                socket,
                socket.getInputStream(),
                deadline,
                properties.readTimeout().toMillis());

        String status = in.line();
        String[] parts = status.split(" ", 3);
        if (parts.length < 2 || !parts[0].startsWith("HTTP/1.") || !parts[1].matches("\\d{3}")) {
            throw new ImageFailure(ImageFailure.UNREACHABLE);
        }
        int code = Integer.parseInt(parts[1]);
        String location = null;
        long length = -1;
        boolean chunked = false;
        for (int i = 0; ; i++) {
            String header = in.line();
            if (header.isEmpty()) {
                break;
            }
            if (i >= MAX_HEADERS) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
            int colon = header.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String name = header.substring(0, colon).strip().toLowerCase(Locale.ROOT);
            String value = header.substring(colon + 1).strip();
            switch (name) {
                case "location" -> location = value;
                case "content-length" -> length = value.matches("\\d{1,18}") ? Long.parseLong(value) : -2;
                case "transfer-encoding" -> chunked = value.equalsIgnoreCase("chunked");
                case "content-encoding" -> {
                    if (!value.equalsIgnoreCase("identity")) {
                        throw new ImageFailure(ImageFailure.INVALID);
                    }
                }
                default -> {}
            }
        }
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
            if (location == null || location.isBlank()) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
            return new Response(null, location);
        }
        if (code != 200 || length == -2) {
            throw new ImageFailure(ImageFailure.UNREACHABLE);
        }
        long max = properties.maxBytes();
        if (length > max) {
            throw new ImageFailure(ImageFailure.TOO_LARGE);
        }
        var body = new ByteArrayOutputStream((int) Math.min(Math.max(length, 0), 64 * 1024));
        if (chunked) {
            readChunked(in, body, max);
        } else {
            readPlain(in, body, max, length);
        }
        return new Response(body.toByteArray(), null);
    }

    private static void readPlain(Reader in, ByteArrayOutputStream body, long max, long length) throws IOException {
        byte[] buffer = new byte[8192];
        while (length < 0 || body.size() < length) {
            int want = length < 0 ? buffer.length : (int) Math.min(buffer.length, length - body.size());
            int n = in.read(buffer, 0, want);
            if (n < 0) {
                if (length >= 0) {
                    throw new ImageFailure(ImageFailure.UNREACHABLE);
                }
                return;
            }
            body.write(buffer, 0, n);
            if (body.size() > max) {
                throw new ImageFailure(ImageFailure.TOO_LARGE);
            }
        }
    }

    private static void readChunked(Reader in, ByteArrayOutputStream body, long max) throws IOException {
        byte[] buffer = new byte[8192];
        while (true) {
            String sizeLine = in.line();
            int semicolon = sizeLine.indexOf(';');
            String hex = (semicolon < 0 ? sizeLine : sizeLine.substring(0, semicolon)).strip();
            if (!hex.matches("[0-9a-fA-F]{1,15}")) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
            long size = Long.parseLong(hex, 16);
            if (size == 0) {
                return;
            }
            if (body.size() + size > max) {
                throw new ImageFailure(ImageFailure.TOO_LARGE);
            }
            long left = size;
            while (left > 0) {
                int n = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                if (n < 0) {
                    throw new ImageFailure(ImageFailure.UNREACHABLE);
                }
                body.write(buffer, 0, n);
                left -= n;
            }
            if (!in.line().isEmpty()) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
        }
    }

    /** Lecture bornée dans le temps : un serveur qui goutte à goutte ne retient pas un téléchargement au-delà du total. */
    private static final class Reader {
        private final Socket socket;
        private final InputStream in;
        private final long deadline;
        private final long readTimeoutMillis;
        private final byte[] buffer = new byte[8192];
        private int position;
        private int limit;

        Reader(Socket socket, InputStream in, long deadline, long readTimeoutMillis) {
            this.socket = socket;
            this.in = in;
            this.deadline = deadline;
            this.readTimeoutMillis = readTimeoutMillis;
        }

        int read(byte[] target, int offset, int length) throws IOException {
            if (position == limit && !fill()) {
                return -1;
            }
            int n = Math.min(length, limit - position);
            System.arraycopy(buffer, position, target, offset, n);
            position += n;
            return n;
        }

        private boolean fill() throws IOException {
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                throw new ImageFailure(ImageFailure.UNREACHABLE);
            }
            socket.setSoTimeout((int) Math.max(1, Math.min(readTimeoutMillis, left / 1_000_000)));
            limit = in.read(buffer, 0, buffer.length);
            position = 0;
            if (limit < 0) {
                limit = 0;
                return false;
            }
            return true;
        }

        /** Une ligne terminée par CRLF (ou LF), sans la terminaison. */
        String line() throws IOException {
            var out = new ByteArrayOutputStream();
            while (true) {
                if (position == limit && !fill()) {
                    throw new ImageFailure(ImageFailure.UNREACHABLE);
                }
                byte b = buffer[position++];
                if (b == '\n') {
                    break;
                }
                if (b != '\r') {
                    out.write(b);
                }
                if (out.size() > MAX_LINE) {
                    throw new ImageFailure(ImageFailure.UNREACHABLE);
                }
            }
            return out.toString(StandardCharsets.ISO_8859_1);
        }
    }

    private static long millis(Duration timeout, long deadline) {
        long left = (deadline - System.nanoTime()) / 1_000_000;
        return Math.max(1, Math.min(timeout.toMillis(), left));
    }
}
