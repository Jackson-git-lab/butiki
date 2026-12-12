package ci.butiki.notifications.messaging;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Dédoublonnage : un événement n'est traité qu'une fois par consommateur. La marque s'écrit dans la transaction des
 * effets ; si elle est annulée, la marque l'est aussi et la nouvelle livraison repart de zéro.
 */
class ProcessedEvents {

    private final JdbcTemplate jdbc;

    ProcessedEvents(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return vrai à la première fois ; faux si l'événement a déjà été traité par ce consommateur */
    boolean markProcessed(String consumer, UUID eventId) {
        return jdbc.update("""
                        INSERT INTO notifications.processed_events (consumer, event_id)
                        VALUES (?, ?) ON CONFLICT DO NOTHING
                        """, consumer, eventId) == 1;
    }
}
