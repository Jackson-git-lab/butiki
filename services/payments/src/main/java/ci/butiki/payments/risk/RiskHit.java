package ci.butiki.payments.risk;

import java.util.Map;
import java.util.UUID;

/** Une règle déclenchée : le sujet visé, les points et les compteurs qui l'expliquent (rien de personnel). */
record RiskHit(RiskRule rule, SubjectType subjectType, UUID subjectId, int points, Map<String, Object> details) {}
