package ci.butiki.gateway;

import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Lectures de catalogue que la vitrine fait en son nom pour les garder en cache : elles ne portent pas de
 * {@code X-Forwarded-For}. Une requête passée par le proxy en porte toujours un : un client ne peut pas se faire
 * passer pour la vitrine.
 */
final class CatalogueReads {

    private static final List<PathPattern> PATTERNS = List.of(
            parse("/public/domains/{host}"),
            parse("/public/shops/{slug}"),
            parse("/public/shops/{slug}/products"),
            parse("/public/shops/{slug}/products/{productId}"),
            parse("/public/shops/{slug}/categories"),
            parse("/public/shops/{slug}/delivery"),
            parse("/public/shops/{slug}/ads"));

    private CatalogueReads() {}

    private static PathPattern parse(String pattern) {
        return PathPatternParser.defaultInstance.parse(pattern);
    }

    static boolean matches(ServerWebExchange exchange) {
        var request = exchange.getRequest();
        var path = request.getPath().pathWithinApplication();
        return HttpMethod.GET.equals(request.getMethod())
                && !request.getHeaders().containsHeader("X-Forwarded-For")
                && PATTERNS.stream().anyMatch(p -> p.matches(path));
    }
}
