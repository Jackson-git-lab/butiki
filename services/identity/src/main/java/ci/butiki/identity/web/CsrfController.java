package ci.butiki.identity.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@Tag(name = "Session")
class CsrfController {

    @GetMapping("/csrf")
    @Operation(
            summary = "Obtenir un jeton CSRF",
            description = "Dépose le cookie XSRF-TOKEN s'il manque. Le front recopie sa valeur dans l'en-tête"
                    + " X-XSRF-TOKEN de chaque POST, PUT, PATCH et DELETE.")
    @ApiResponse(responseCode = "204", description = "Cookie XSRF-TOKEN présent")
    ResponseEntity<Void> csrf(@Parameter(hidden = true) CsrfToken token) {
        // Lire le jeton suffit : le dépôt le crée et écrit le cookie s'il n'existait pas.
        token.getToken();
        return ResponseEntity.noContent().build();
    }
}
