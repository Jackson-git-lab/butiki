package ci.butiki.commerce.orders;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

/** Une ligne de l'historique des statuts ; {@code fromStatus} est null pour la création. */
@Embeddable
public class StatusChange {

    @Enumerated(EnumType.STRING)
    private OrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    private OrderStatus toStatus;

    private String reason;

    @Enumerated(EnumType.STRING)
    private Actor actor;

    private Instant changedAt;

    protected StatusChange() {}

    StatusChange(OrderStatus fromStatus, OrderStatus toStatus, String reason, Actor actor, Instant changedAt) {
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.reason = reason;
        this.actor = actor;
        this.changedAt = changedAt;
    }

    public OrderStatus getFromStatus() {
        return fromStatus;
    }

    public OrderStatus getToStatus() {
        return toStatus;
    }

    public String getReason() {
        return reason;
    }

    public Actor getActor() {
        return actor;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
