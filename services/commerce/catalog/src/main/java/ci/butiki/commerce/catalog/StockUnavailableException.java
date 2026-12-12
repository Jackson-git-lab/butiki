package ci.butiki.commerce.catalog;

import java.util.List;

/** Le stock ne suffit plus pour certaines lignes ; la commande est refusée en entier. */
public class StockUnavailableException extends RuntimeException {

    private final List<StockReservations.Line> missing;

    public StockUnavailableException(List<StockReservations.Line> missing) {
        super("Stock insuffisant pour " + missing.size() + " ligne(s)");
        this.missing = List.copyOf(missing);
    }

    /** Les lignes demandées qui ne peuvent pas être servies. */
    public List<StockReservations.Line> missing() {
        return missing;
    }
}
