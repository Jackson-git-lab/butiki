package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Le client DNS du JDK face à un résolveur local : réponse, nom inconnu, silence. */
class JndiDnsLookupTest {

    private DatagramSocket server;
    private JndiDnsLookup dns;

    @BeforeEach
    void resolver() throws IOException {
        server = new DatagramSocket(0, InetAddress.getLoopbackAddress());
        dns = new JndiDnsLookup(List.of("127.0.0.1:" + server.getLocalPort()), Duration.ofMillis(500));
        Thread.ofVirtual().start(this::serve);
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void theRecordsOfAKnownNameAreReturned() {
        assertThat(dns.lookup("chez-awa.test", "A")).containsExactly("203.0.113.10");
    }

    @Test
    void anAbsentNameIsAnEmptyAnswer() {
        assertThat(dns.lookup("absent.test", "A")).isEmpty();
    }

    @Test
    void silenceIsNotAnAnswer() {
        assertThatThrownBy(() -> dns.lookup("muet.test", "A")).isInstanceOf(DnsLookup.Unavailable.class);
    }

    /** Répond une adresse à tout nom, sauf {@code absent} (NXDOMAIN) et {@code muet} (aucune réponse). */
    private void serve() {
        var buffer = new byte[512];
        while (!server.isClosed()) {
            try {
                var query = new DatagramPacket(buffer, buffer.length);
                server.receive(query);
                int end = 12;
                while (buffer[end] != 0) {
                    end += buffer[end] + 1;
                }
                // La question : le nom, son octet final, le type et la classe.
                byte[] question = Arrays.copyOfRange(buffer, 12, end + 5);
                String name = new String(question);
                if (name.contains("muet")) {
                    continue;
                }
                boolean absent = name.contains("absent");
                var reply = ByteBuffer.allocate(512)
                        .put(buffer, 0, 2)
                        .putShort((short) (absent ? 0x8183 : 0x8180))
                        .putShort((short) 1)
                        .putShort((short) (absent ? 0 : 1))
                        .putInt(0)
                        .put(question);
                if (!absent) {
                    reply.putShort((short) 0xC00C) // renvoi vers le nom de la question
                            .putShort((short) 1)
                            .putShort((short) 1)
                            .putInt(60)
                            .putShort((short) 4)
                            .put(new byte[] {(byte) 203, 0, 113, 10});
                }
                server.send(new DatagramPacket(reply.array(), reply.position(), query.getSocketAddress()));
            } catch (IOException closed) {
                return;
            }
        }
    }
}
