package ci.butiki.gateway;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/** Liste d'adresses et de plages CIDR ({@code 203.0.113.7}, {@code 10.0.0.0/8}, {@code 2001:db8::/32}). */
final class IpRanges {

    private record Range(byte[] network, int bits) {

        boolean contains(byte[] address) {
            if (address.length != network.length) {
                return false;
            }
            int whole = bits / 8;
            for (int i = 0; i < whole; i++) {
                if (address[i] != network[i]) {
                    return false;
                }
            }
            int rest = bits % 8;
            if (rest == 0) {
                return true;
            }
            int mask = 0xFF << (8 - rest) & 0xFF;
            return (address[whole] & mask) == (network[whole] & mask);
        }
    }

    private final List<Range> ranges;

    /** @throws IllegalArgumentException si une entrée n'est ni une adresse ni une plage valable */
    IpRanges(List<String> entries) {
        this.ranges = entries.stream().map(IpRanges::parse).toList();
    }

    boolean isEmpty() {
        return ranges.isEmpty();
    }

    boolean contains(InetAddress address) {
        byte[] bytes = address.getAddress();
        return ranges.stream().anyMatch(r -> r.contains(bytes));
    }

    private static Range parse(String entry) {
        int slash = entry.indexOf('/');
        String host = slash < 0 ? entry : entry.substring(0, slash);
        // Une adresse littérale ne déclenche aucune résolution DNS.
        if (!host.matches("[0-9a-fA-F:.]+")) {
            throw new IllegalArgumentException("Adresse ou plage invalide dans ADMIN_ALLOWED_IPS : " + entry);
        }
        byte[] network;
        try {
            network = InetAddress.getByName(host).getAddress();
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Adresse ou plage invalide dans ADMIN_ALLOWED_IPS : " + entry, e);
        }
        int bits = network.length * 8;
        if (slash >= 0) {
            try {
                bits = Integer.parseInt(entry.substring(slash + 1));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Plage invalide dans ADMIN_ALLOWED_IPS : " + entry, e);
            }
            if (bits < 0 || bits > network.length * 8) {
                throw new IllegalArgumentException("Plage invalide dans ADMIN_ALLOWED_IPS : " + entry);
            }
        }
        return new Range(network, bits);
    }
}
