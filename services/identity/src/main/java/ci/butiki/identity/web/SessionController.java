package ci.butiki.identity.web;

import ci.butiki.identity.session.SessionService;
import ci.butiki.identity.session.SessionService.Tokens;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@Tag(name = "Session")
class SessionController {

    record SessionRefreshed(UUID accountId, long expiresInSeconds) {}

    record ShopChoice(UUID shopId) {}

    private final SessionService sessions;
    private final SessionCookies cookies;
    private final Clock clock;

    SessionController(SessionService sessions, SessionCookies cookies, Clock clock) {
        this.sessions = sessions;
        this.cookies = cookies;
        this.clock = clock;
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Renouveler les jetons",
            description = "Échange le cookie butiki_refresh contre de nouveaux cookies. Un jeton ne sert qu'une fois :"
                    + " s'il revient plus tard, la session est fermée (session.reused).")
    ResponseEntity<SessionRefreshed> refresh(
            @Parameter(hidden = true) @CookieValue(name = SessionCookies.REFRESH, required = false)
                    String refreshToken) {
        return renewed(sessions.refresh(refreshToken));
    }

    @PostMapping("/shop")
    @Operation(
            summary = "Changer de boutique",
            description = "Comme /auth/refresh, sur une autre boutique du compte (voir GET /me/shops).")
    @ApiResponse(responseCode = "200", description = "Nouveaux cookies")
    @ApiResponse(responseCode = "401", description = "session.missing, session.invalid ou session.superseded")
    @ApiResponse(responseCode = "403", description = "shop.not-member ou account.suspended")
    ResponseEntity<SessionRefreshed> switchShop(
            @Parameter(hidden = true) @CookieValue(name = SessionCookies.REFRESH, required = false) String refreshToken,
            @RequestBody ShopChoice choice) {
        return renewed(sessions.switchShop(refreshToken, choice.shopId()));
    }

    private ResponseEntity<SessionRefreshed> renewed(Tokens tokens) {
        var headers = new HttpHeaders();
        cookies.write(headers, tokens);
        long expiresIn = Duration.between(clock.instant(), tokens.accessToken().expiresAt())
                .toSeconds();
        return ResponseEntity.ok().headers(headers).body(new SessionRefreshed(tokens.accountId(), expiresIn));
    }

    @PostMapping("/logout")
    @Operation(summary = "Se déconnecter", description = "Ferme la session de cet appareil et efface les cookies.")
    ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = SessionCookies.REFRESH, required = false)
                    String refreshToken) {
        sessions.logout(refreshToken);
        var headers = new HttpHeaders();
        cookies.clear(headers);
        return ResponseEntity.noContent().headers(headers).build();
    }
}
