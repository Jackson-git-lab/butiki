package ci.butiki.commerce.media;

import java.time.Clock;
import java.time.Duration;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Efface définitivement les photos d'origine restées dans le stockage : celles d'avant l'effacement après traitement,
 * les envois jamais confirmés, les traitements en échec. Elle lit le stockage et non la base : aucune boutique n'est
 * à choisir et les fichiers orphelins sont pris aussi. Toutes les instances peuvent la lancer.
 */
class OriginalPurge {

    /** Bien au-delà de la validité d'une URL d'envoi et de la durée d'un traitement. */
    static final Duration MIN_AGE = Duration.ofHours(24);

    private static final Pattern ORIGINAL = Pattern.compile("^shops/[0-9a-f-]{36}/media/[0-9a-f-]{36}/original$");
    private static final Logger log = LoggerFactory.getLogger(OriginalPurge.class);

    private final MediaStorage storage;
    private final Clock clock;

    OriginalPurge(MediaStorage storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    @Scheduled(
            initialDelayString = "${butiki.media.original-purge.initial-delay:5m}",
            fixedDelayString = "${butiki.media.original-purge.interval:24h}")
    void run() {
        try {
            int purged = purge();
            if (purged > 0) {
                log.info("{} photo(s) d'origine effacée(s)", purged);
            }
        } catch (RuntimeException e) {
            log.warn("Purge des photos d'origine impossible : {}", e.toString());
        }
    }

    /** @return le nombre de fichiers effacés */
    int purge() {
        int purged = 0;
        for (String key : storage.keysOlderThan("shops/", clock.instant().minus(MIN_AGE))) {
            if (!ORIGINAL.matcher(key).matches()) {
                continue;
            }
            try {
                storage.delete(key);
                purged++;
            } catch (RuntimeException e) {
                log.warn("Fichier {} non effacé : {}", key, e.toString());
            }
        }
        return purged;
    }
}
