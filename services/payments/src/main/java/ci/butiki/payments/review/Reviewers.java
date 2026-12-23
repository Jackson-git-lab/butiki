package ci.butiki.payments.review;

import ci.butiki.payments.secrets.NumberFingerprint;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** L'auteur d'une décision, d'après son jeton et sa requête. */
@Component
public class Reviewers {

    private final NumberFingerprint fingerprint;

    Reviewers(NumberFingerprint fingerprint) {
        this.fingerprint = fingerprint;
    }

    /** Le service n'est joignable que par la passerelle, qui pose {@code X-Client-Ip} en écrasant toute valeur reçue. */
    public Reviewer of(Jwt jwt, HttpServletRequest request) {
        String forwarded = request.getHeader("X-Client-Ip");
        String ip = forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
        byte[] hash = ip == null || ip.isBlank() ? null : HexFormat.of().parseHex(fingerprint.of("ip:" + ip));
        return new Reviewer(UUID.fromString(jwt.getSubject()), hash);
    }
}
