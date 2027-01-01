package ci.butiki.commerce.audit;

import java.util.List;

/** Les journaux d'un module. */
public interface AuditSource {

    /** Les {@code limit} lignes les plus récentes avant le curseur, de la plus récente à la plus ancienne. */
    List<AuditEntry> before(AuditCursor cursor, int limit);
}
