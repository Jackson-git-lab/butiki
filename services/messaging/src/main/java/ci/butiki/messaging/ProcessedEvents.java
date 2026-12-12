package ci.butiki.messaging;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Dédoublonnage : un événement n'est traité qu'une fois par consommateur. La marque s'écrit dans la transaction des
 * effets ; si elle est annulée, la marque l'est aussi et la nouvelle livraison repart de zéro.
 */
public class ProcessedEvents {

    private static final Pattern TABLE = Pattern.compile("^[a-z_]+\\.[a-z_]+$");

    private final JdbcTemplate jdbc;
    private final String insert;

    /** @param table table des marques du service, {@code schéma.table} (colonnes {@code consumer}, {@code event_id}) */
    public ProcessedEvents(JdbcTemplate jdbc, String table) {
        if (!TABLE.matcher(table).matches()) {
            throw new IllegalArgumentException("Nom de table invalide : " + table);
        }
        this.jdbc = jdbc;
        this.insert = "insert into %s (consumer, event_id) values (?, ?) on conflict do nothing".formatted(table);
    }

    /** @return vrai à la première fois ; faux si l'événement a déjà été traité par ce consommateur */
    public boolean markProcessed(String consumer, UUID eventId) {
        return jdbc.update(insert, consumer, eventId) == 1;
    }
}
