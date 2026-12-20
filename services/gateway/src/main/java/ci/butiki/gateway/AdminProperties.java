package ci.butiki.gateway;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Routes d'administration ({@code butiki.gateway.admin}).
 *
 * @param allowedIps adresses ou plages CIDR (IPv4 ou IPv6) autorisées à joindre {@code /admin/*} et
 *     {@code /api/admin/*} ; vide = personne
 */
@ConfigurationProperties("butiki.gateway.admin")
public record AdminProperties(List<String> allowedIps) {

    public AdminProperties {
        allowedIps = allowedIps == null
                ? List.of()
                : allowedIps.stream()
                        .map(String::strip)
                        .filter(s -> !s.isEmpty())
                        .toList();
    }
}
