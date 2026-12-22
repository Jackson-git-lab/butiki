package ci.butiki.commerce.orders;

/** Période de statistiques refusée (voir {@link StatsErrors}). */
public class StatsRejectedException extends RuntimeException {

    StatsRejectedException(String message) {
        super(message);
    }
}
