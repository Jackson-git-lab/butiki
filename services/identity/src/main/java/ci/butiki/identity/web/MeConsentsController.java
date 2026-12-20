package ci.butiki.identity.web;

import ci.butiki.identity.consent.ConsentChannel;
import ci.butiki.identity.consent.Consents;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Consentements marketing du compte connecté : explicites, par canal, retirables à tout moment. */
@RestController
@RequestMapping("/me/consents")
@Tag(name = "Session")
class MeConsentsController {

    record ChannelState(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean granted,

            @Schema(description = "Dernier changement ; absent tant que le compte ne s'est jamais prononcé")
            Instant changedAt) {}

    record ConsentsResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ChannelState sms,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ChannelState email) {}

    /** Un canal absent (null) ne change pas. */
    record ConsentsRequest(Boolean sms, Boolean email) {}

    private final Consents consents;

    MeConsentsController(Consents consents) {
        this.consents = consents;
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Consentements marketing du compte", description = "Rien n'est consenti par défaut.")
    ConsentsResponse getConsents(@AuthenticationPrincipal Jwt jwt) {
        return response(consents.of(UUID.fromString(jwt.getSubject())));
    }

    @PutMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Donner ou retirer un consentement",
            description = "Les canaux absents ne changent pas. Retirer un consentement est immédiat.")
    @ApiResponse(responseCode = "400", description = "Aucun canal précisé")
    ConsentsResponse updateConsents(@AuthenticationPrincipal Jwt jwt, @RequestBody ConsentsRequest body) {
        Map<ConsentChannel, Boolean> changes = new EnumMap<>(ConsentChannel.class);
        if (body.sms() != null) {
            changes.put(ConsentChannel.SMS, body.sms());
        }
        if (body.email() != null) {
            changes.put(ConsentChannel.EMAIL, body.email());
        }
        if (changes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return response(consents.update(UUID.fromString(jwt.getSubject()), changes));
    }

    private static ConsentsResponse response(Map<ConsentChannel, Consents.State> states) {
        return new ConsentsResponse(state(states.get(ConsentChannel.SMS)), state(states.get(ConsentChannel.EMAIL)));
    }

    private static ChannelState state(Consents.State state) {
        return new ChannelState(state.granted(), state.changedAt());
    }
}
