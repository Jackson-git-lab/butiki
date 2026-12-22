package ci.butiki.commerce.catalog;

import java.net.Inet4Address;
import java.net.InetAddress;

/**
 * Une adresse est-elle joignable sur l'Internet public ? Tout ce qui ne l'est pas (boucle locale, réseaux privés,
 * lien-local dont les métadonnées des clouds, CGNAT, multicast, réservé, documentation) est refusé, y compris quand
 * une adresse IPv4 est cachée dans une adresse IPv6 (mappée, NAT64, 6to4).
 */
final class ImageAddresses {

    private ImageAddresses() {}

    static boolean isPublic(InetAddress address) {
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address || b.length == 4) {
            return publicV4(b, 0);
        }
        if (b.length != 16) {
            return false;
        }
        boolean zeroPrefix = true;
        for (int i = 0; i < 10; i++) {
            zeroPrefix &= b[i] == 0;
        }
        // ::ffff:a.b.c.d (IPv4 mappée)
        if (zeroPrefix && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF) {
            return publicV4(b, 12);
        }
        // 64:ff9b::/96 (NAT64) : l'adresse IPv4 cachée décide ; 64:ff9b:1::/48 (NAT64 local) est refusé
        if (b[0] == 0x00 && b[1] == 0x64 && (b[2] & 0xFF) == 0xFF && (b[3] & 0xFF) == 0x9B) {
            boolean rest = true;
            for (int i = 4; i < 12; i++) {
                rest &= b[i] == 0;
            }
            return rest && publicV4(b, 12);
        }
        // Seul 2000::/3 (unicast global) peut être public ; tout le reste (::, ::1, fc00::/7, fe80::/10, ff00::/8...)
        // non
        if ((b[0] & 0xE0) != 0x20) {
            return false;
        }
        int w0 = (b[0] & 0xFF) << 8 | (b[1] & 0xFF);
        int w1 = (b[2] & 0xFF) << 8 | (b[3] & 0xFF);
        if (w0 == 0x2002) {
            // 6to4 : l'IPv4 est dans les 32 bits suivants
            return publicV4(b, 2);
        }
        if (w0 == 0x2001
                && (w1 == 0x0000 // Teredo
                        || w1 == 0x0db8 // documentation
                        || w1 == 0x0002 // tests de performance
                        || (w1 & 0xFFF0) == 0x0010 // ORCHID
                        || (w1 & 0xFFF0) == 0x0020)) {
            return false;
        }
        // 3fff::/20 (documentation)
        return !(w0 == 0x3fff && (w1 & 0xF000) == 0);
    }

    /** @param at position des 4 octets de l'adresse IPv4 dans le tableau */
    private static boolean publicV4(byte[] b, int at) {
        int a = b[at] & 0xFF;
        int c = b[at + 1] & 0xFF;
        int d = b[at + 2] & 0xFF;
        return switch (a) {
            case 0, 10, 127 -> false;
            case 100 -> (c & 0xC0) != 64; // 100.64.0.0/10 (CGNAT)
            case 169 -> c != 254;
            case 172 -> (c & 0xF0) != 16;
            case 192 -> !(c == 168 || (c == 0 && (d == 0 || d == 2)) || (c == 88 && d == 99));
            case 198 -> !((c & 0xFE) == 18 || (c == 51 && d == 100));
            case 203 -> !(c == 0 && d == 113);
            default -> a < 224; // multicast, réservé et diffusion
        };
    }
}
