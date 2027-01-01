package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Ligne de {@code shop.custom_domains}. */
record CustomDomain(
        UUID shopId,
        UUID id,
        String host,
        boolean primary,
        CustomDomainStatus status,
        String token,
        Instant verifiedAt,
        Instant lastCheckedAt,
        Instant failingSince,
        List<DomainProblem> problems) {}
