package ci.butiki.commerce.media;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@StaffAccess(StaffPermission.CATALOG)
@RestController
@RequestMapping("/shops/{shopId}/media")
@Tag(name = "Médias")
class MediaController {

    record UploadRequest(String contentType, long sizeBytes) {}

    /** Envoyer le fichier par {@code PUT url}, avec exactement ces en-têtes. */
    record UploadResponse(UUID mediaId, URI uploadUrl, Map<String, String> headers, Instant expiresAt) {}

    record Size(int width, URI url) {}

    /**
     * @param srcset prêt pour {@code <img srcset>} : « url 320w, url 640w… »
     */
    record MediaResponse(
            UUID id,
            MediaStatus status,
            Integer width,
            Integer height,
            List<Size> sizes,
            String srcset,
            String failureReason) {}

    private final MediaUploads uploads;

    MediaController(MediaUploads uploads) {
        this.uploads = uploads;
    }

    @PostMapping
    @Operation(
            summary = "Préparer l'envoi d'une image",
            description =
                    "JPEG, PNG ou WebP, 10 Mo au plus. Renvoie une URL signée valable 10 minutes : le navigateur y"
                            + " envoie le fichier directement, puis appelle complete.")
    @ApiResponse(responseCode = "201", description = "URL d'envoi")
    @ApiResponse(responseCode = "400", description = "media.unsupported-type ou media.too-large")
    ResponseEntity<UploadResponse> startMediaUpload(@PathVariable UUID shopId, @RequestBody UploadRequest body) {
        var upload = uploads.start(body.contentType(), body.sizeBytes());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new UploadResponse(
                        upload.media().getId(),
                        upload.url(),
                        Map.of("Content-Type", body.contentType()),
                        upload.expiresAt()));
    }

    @PostMapping("/{mediaId}/complete")
    @Operation(
            summary = "Confirmer l'envoi",
            description = "Vérifie que le fichier est arrivé, puis génère les tailles en arrière-plan : relire le média"
                    + " jusqu'à READY ou FAILED.")
    @ApiResponse(responseCode = "202", description = "Traitement lancé")
    @ApiResponse(responseCode = "409", description = "media.not-uploaded : fichier absent ou de la mauvaise taille")
    ResponseEntity<MediaResponse> completeMediaUpload(@PathVariable UUID shopId, @PathVariable UUID mediaId) {
        return ResponseEntity.accepted().body(response(uploads.complete(mediaId)));
    }

    @GetMapping("/{mediaId}")
    @Operation(summary = "Lire un média", description = "Les tailles sont là quand le statut est READY.")
    @ApiResponse(responseCode = "404", description = "media.not-found")
    MediaResponse getMedia(@PathVariable UUID shopId, @PathVariable UUID mediaId) {
        return response(uploads.get(mediaId));
    }

    private MediaResponse response(Media item) {
        List<Size> sizes = item.getWidths().stream()
                .map(w -> new Size(w, uploads.url(item, w)))
                .toList();
        String srcset = sizes.isEmpty()
                ? null
                : sizes.stream().map(s -> s.url() + " " + s.width() + "w").collect(Collectors.joining(", "));
        return new MediaResponse(
                item.getId(),
                item.getStatus(),
                item.getWidth(),
                item.getHeight(),
                sizes,
                srcset,
                item.getFailureReason());
    }
}
