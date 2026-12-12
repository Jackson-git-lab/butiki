package ci.butiki.jekosim;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/** Latence, erreur 500, blocage 429 et coupure sur les routes {@code /partner_api}. */
@Component
class FaultFilter extends OncePerRequestFilter {

    private final Faults faults;

    FaultFilter(Faults faults) {
        this.faults = faults;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/partner_api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (faults.rateLimited()) {
            json(
                    response,
                    429,
                    "{\"statusCode\":429,\"error\":\"Too Many Requests\","
                            + "\"message\":\"Rate limit exceeded. Please retry after some time.\"}");
            return;
        }
        var fault = faults.takeForCall(request.getRequestURI()).orElse(null);
        if (fault == null) {
            chain.doFilter(request, response);
            return;
        }
        if (fault.type() == Faults.Type.LATENCY) {
            pause(fault.delayMs());
            chain.doFilter(request, response);
            return;
        }
        boolean cut = fault.type() == Faults.Type.CUT;
        if (fault.processed() == null ? cut : fault.processed()) {
            // La réponse reste dans le tampon et n'est jamais envoyée.
            chain.doFilter(request, new ContentCachingResponseWrapper(response));
        }
        if (cut) {
            // Longueur annoncée jamais atteinte, puis erreur : le serveur ferme la connexion.
            response.setContentType("application/json");
            response.setContentLength(1024);
            response.getOutputStream().write('{');
            response.flushBuffer();
            throw new IOException("Coupure simulée");
        }
        response.reset();
        json(response, 500, "{\"id\":\"internal_server_error\",\"message\":\"Internal server error\"}");
    }

    private static void json(HttpServletResponse response, int status, String body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write(body);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
