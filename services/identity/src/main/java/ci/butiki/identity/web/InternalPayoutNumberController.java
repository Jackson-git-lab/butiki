package ci.butiki.identity.web;

import ci.butiki.identity.otp.OtpService;
import ci.butiki.identity.payout.PayoutNumberNotices;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Appels de Paiements pendant un changement de numéro de reversement. Comme {@link InternalShopController} : secret
 * entre services et jeton du propriétaire de la boutique, jamais depuis le navigateur.
 */
@RestController
@Hidden
@RequestMapping("/internal/shops/{shopId}/payout-number")
@PreAuthorize("@shopAccess.owns(#shopId)")
class InternalPayoutNumberController {

    record CodeRequest(@NotBlank @Size(max = 32) String phone) {}

    record CodeVerification(
            @NotBlank @Size(max = 32) String phone,
            @NotBlank @Pattern(regexp = "\\d{6}") String code) {}

    record Notice(
            @NotBlank @Size(max = 32) String previousNumber,
            @NotBlank @Size(max = 32) String newNumberMasked,
            @NotNull URI cancelUrl) {}

    private final OtpService otp;
    private final PayoutNumberNotices notices;
    private final byte[] internalToken;

    InternalPayoutNumberController(
            OtpService otp, PayoutNumberNotices notices, @Value("${butiki.internal.token}") String internalToken) {
        this.otp = otp;
        this.notices = notices;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/code")
    ResponseEntity<Void> sendCode(
            @PathVariable UUID shopId,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token,
            @Valid @RequestBody CodeRequest body,
            @AuthenticationPrincipal Jwt jwt,
            Locale locale) {
        if (refused(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        otp.requestPayoutNumberCode(shopId, account(jwt), body.phone(), locale);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/code/verify")
    ResponseEntity<Void> verifyCode(
            @PathVariable UUID shopId,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token,
            @Valid @RequestBody CodeVerification body,
            @AuthenticationPrincipal Jwt jwt) {
        if (refused(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        otp.verifyPayoutNumberCode(shopId, account(jwt), body.phone(), body.code());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/notice")
    ResponseEntity<Void> notice(
            @PathVariable UUID shopId,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token,
            @Valid @RequestBody Notice body,
            @AuthenticationPrincipal Jwt jwt) {
        if (refused(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        notices.send(account(jwt), body.previousNumber(), body.newNumberMasked(), body.cancelUrl());
        return ResponseEntity.noContent().build();
    }

    /** Comparaison en temps constant : la durée de la réponse ne dit rien du secret. */
    private boolean refused(String token) {
        return token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8));
    }

    private static UUID account(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
