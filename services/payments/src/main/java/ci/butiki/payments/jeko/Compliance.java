package ci.butiki.payments.jeko;

import java.net.URI;

/**
 * Vérification hébergée par Jèko.
 *
 * @param url page à ouvrir par le commerçant, déjà contrôlée (hôte autorisé)
 */
public record Compliance(String id, ComplianceType type, ComplianceStatus status, String businessId, URI url) {}
