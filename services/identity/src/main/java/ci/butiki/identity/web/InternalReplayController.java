package ci.butiki.identity.web;

import ci.butiki.identity.privacy.AccountDeletions;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rejeu des suppressions de compte après la restauration d'une sauvegarde (docs/exploitation/effacements.md). N'existe
 * que pendant le rejeu ({@code butiki.privacy.replay-enabled}), exige le secret entre services, et la passerelle ne
 * route pas {@code /internal/**}.
 */
@RestController
@Hidden
@ConditionalOnBooleanProperty("butiki.privacy.replay-enabled")
class InternalReplayController {

    record Accounts(List<UUID> accountIds) {}

    record Started(int started, int absent, int refused) {}

    private final AccountDeletions deletions;
    private final byte[] internalToken;

    InternalReplayController(AccountDeletions deletions, @Value("${butiki.internal.token}") String internalToken) {
        this.deletions = deletions;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/internal/privacy/replay/accounts")
    ResponseEntity<Started> replay(
            @RequestBody Accounts body,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token) {
        if (!allowed(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        int started = 0;
        int absent = 0;
        int refused = 0;
        for (UUID accountId : body.accountIds()) {
            switch (deletions.replay(accountId)) {
                case STARTED -> started++;
                case ABSENT -> absent++;
                case REFUSED -> refused++;
            }
        }
        return ResponseEntity.ok(new Started(started, absent, refused));
    }

    @PostMapping("/internal/privacy/replay/accounts/status")
    ResponseEntity<AccountDeletions.ReplayState> status(
            @RequestBody Accounts body,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token) {
        if (!allowed(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(deletions.replayState(body.accountIds()));
    }

    /** Comparaison en temps constant : la durée de la réponse ne dit rien du secret. */
    private boolean allowed(String token) {
        return token != null && MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8));
    }
}
