package ci.butiki.commerce.tenancy;

/**
 * Empreinte à clé d'une adresse IP, pour la reconnaître sans la garder (implémenté par le module orders, qui détient la
 * clé).
 */
public interface IpFingerprints {

    /** @return l'empreinte, ou null sans valeur */
    String of(String value);
}
