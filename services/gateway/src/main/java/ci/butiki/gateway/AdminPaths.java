package ci.butiki.gateway;

import java.util.List;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** Routes d'administration : {@code /admin/**}, et {@code /api/admin/**} vu de l'extérieur du proxy. */
final class AdminPaths {

    private static final List<PathPattern> PATTERNS = List.of(
            PathPatternParser.defaultInstance.parse("/admin/**"),
            PathPatternParser.defaultInstance.parse("/api/admin/**"));

    private AdminPaths() {}

    static boolean matches(ServerWebExchange exchange) {
        var path = exchange.getRequest().getPath().pathWithinApplication();
        return PATTERNS.stream().anyMatch(p -> p.matches(path));
    }
}
