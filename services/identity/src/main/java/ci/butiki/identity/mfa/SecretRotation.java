package ci.butiki.identity.mfa;

import ci.butiki.identity.mfa.MfaStore.Credentials;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rechiffre chaque nuit les secrets dont la clé n'est plus la clé active, pour pouvoir retirer l'ancienne clé. Le
 * changement de clé se fait en trois temps : ajouter la nouvelle version, la rendre active, puis retirer l'ancienne
 * une fois la tâche passée.
 *
 * <p>Plusieurs instances peuvent la lancer en même temps : une ligne déjà rechiffrée n'est pas reprise (la mise à jour
 * est conditionnée à la version lue).
 */
@Component
class SecretRotation {

    private static final Logger log = LoggerFactory.getLogger(SecretRotation.class);
    private static final int BATCH = 200;

    private final MfaStore store;
    private final SecretCipher cipher;

    SecretRotation(MfaStore store, SecretCipher cipher) {
        this.store = store;
        this.cipher = cipher;
    }

    @Scheduled(cron = "${butiki.mfa.reencrypt-cron}")
    public void scheduled() {
        log.info("Rechiffrement des secrets : {} ligne(s)", reencrypt());
    }

    /** Rechiffre tout ce qui l'est encore avec une autre clé ; renvoie le nombre de lignes traitées. */
    int reencrypt() {
        int done = 0;
        List<Credentials> batch;
        do {
            batch = store.withOtherKeyVersion(cipher.activeVersion(), BATCH);
            int progress = 0;
            for (Credentials row : batch) {
                try {
                    byte[] secret = cipher.decrypt(row.secret(), row.accountId());
                    if (store.replaceSecret(
                            row.accountId(), row.secret().keyVersion(), cipher.encrypt(secret, row.accountId()))) {
                        progress++;
                    }
                } catch (IllegalStateException e) {
                    // Clé retirée trop tôt ou ligne altérée : à traiter à la main, sans bloquer les autres.
                    log.error(
                            "Secret du compte {} illisible : version de clé {}",
                            row.accountId(),
                            row.secret().keyVersion());
                }
            }
            done += progress;
            // Une ligne qu'on n'a pas pu remplacer sera reprise à la prochaine passe : ne pas boucler pour elle.
            if (progress == 0) {
                break;
            }
        } while (batch.size() == BATCH);
        return done;
    }
}
