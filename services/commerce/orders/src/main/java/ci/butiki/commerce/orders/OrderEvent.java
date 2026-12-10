package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.Ids;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.slf4j.MDC;

/**
 * Événement à publier, écrit dans la même transaction que le changement de la commande : soit les deux sont
 * enregistrés, soit aucun. Le relais de l'application l'envoie ensuite à RabbitMQ.
 *
 * <p>Nommée autrement que celle du catalogue : entités JPA et repositories partagent un seul espace de noms
 * dans l'application.
 */
@Entity
@Table(name = "outbox_events", schema = "orders")
class OrderEvent {

    /** Clé du MDC remplie par la trace de la requête (identifiant posé par la passerelle). */
    private static final String CORRELATION_FIELD = "X-Correlation-Id";

    @Id
    private UUID id;

    private UUID shopId;
    private String type;
    private int version;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> payload;

    private String correlationId;
    private Instant occurredAt;
    private Instant publishedAt;

    protected OrderEvent() {}

    OrderEvent(UUID shopId, String type, int version, Map<String, Object> payload, Instant occurredAt) {
        this.id = Ids.next();
        this.shopId = shopId;
        this.type = type;
        this.version = version;
        this.payload = payload;
        this.correlationId = MDC.get(CORRELATION_FIELD);
        this.occurredAt = occurredAt;
    }

    UUID getId() {
        return id;
    }

    String getType() {
        return type;
    }

    Map<String, Object> getPayload() {
        return payload;
    }
}
