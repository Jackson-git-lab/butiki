package ci.butiki.payments.secrets;

/**
 * Secret chiffré, tel qu'il est rangé en base.
 *
 * @param data nonce suivi du texte chiffré et de son étiquette d'authentification
 * @param keyVersion version de la clé maître ({@code secret_key_version})
 */
public record EncryptedSecret(byte[] data, int keyVersion) {}
