package ci.butiki.identity.web;

import ci.butiki.identity.session.SessionService.Tokens;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Les jetons voyagent uniquement dans des cookies {@code HttpOnly} : le JavaScript de la page ne peut pas les lire,
 * donc une faille XSS ne permet pas de les voler (contrairement au localStorage).
 *
 * <ul>
 *   <li>{@code butiki_access} : jeton d'accès, envoyé à toute l'API ;
 *   <li>{@code butiki_refresh} : jeton de rafraîchissement, envoyé seulement sous {@code /auth}, où il sert.
 * </ul>
 *
 * <p>{@code SameSite=Lax} : le navigateur ne les joint pas aux requêtes POST venues d'un autre site.
 */
@Component
@EnableConfigurationProperties(SessionCookies.Settings.class)
class SessionCookies {

    static final String ACCESS = "butiki_access";
    static final String REFRESH = "butiki_refresh";

    /**
     * Réglages des cookies ({@code butiki.cookies}).
     *
     * @param secure {@code Secure} : envoyés seulement en HTTPS ({@code localhost} compte comme sûr)
     * @param domain domaine des cookies ; vide = l'hôte de l'API seulement
     * @param refreshPath chemin du cookie de rafraîchissement, tel que le voit le navigateur
     */
    @ConfigurationProperties("butiki.cookies")
    record Settings(boolean secure, String domain, String refreshPath) {}

    private final Settings settings;
    private final Clock clock;

    SessionCookies(Settings settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    void write(HttpHeaders headers, Tokens tokens) {
        Instant now = clock.instant();
        headers.add(
                HttpHeaders.SET_COOKIE,
                cookie(
                        ACCESS,
                        tokens.accessToken().value(),
                        "/",
                        Duration.between(now, tokens.accessToken().expiresAt())));
        headers.add(
                HttpHeaders.SET_COOKIE,
                cookie(
                        REFRESH,
                        tokens.refreshToken(),
                        settings.refreshPath(),
                        Duration.between(now, tokens.refreshExpiresAt())));
    }

    void clear(HttpHeaders headers) {
        headers.add(HttpHeaders.SET_COOKIE, cookie(ACCESS, "", "/", Duration.ZERO));
        headers.add(HttpHeaders.SET_COOKIE, cookie(REFRESH, "", settings.refreshPath(), Duration.ZERO));
    }

    private String cookie(String name, String value, String path, Duration maxAge) {
        var cookie = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(settings.secure())
                .sameSite("Lax")
                .path(path)
                .maxAge(maxAge);
        if (settings.domain() != null && !settings.domain().isBlank()) {
            cookie.domain(settings.domain());
        }
        return cookie.build().toString();
    }
}
