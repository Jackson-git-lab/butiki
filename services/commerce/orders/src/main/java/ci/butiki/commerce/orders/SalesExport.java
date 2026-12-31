package ci.butiki.commerce.orders;

import ci.butiki.commerce.export.ExportPeriod;
import ci.butiki.commerce.export.ExportRejectedException;
import ci.butiki.commerce.export.ExportSheet;
import ci.butiki.commerce.orders.SalesExportQueries.Operation;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Export comptable des ventes de la boutique courante. Seul ce que Commerce enregistre y figure : les frais sont
 * ceux que le client a payés, et le montant d'un remboursement déclaré par le commerçant, qui n'est pas conservé sur
 * la commande, reste vide.
 */
@Service
class SalesExport {

    private final SalesExportQueries queries;
    private final PlanLimits limits;
    private final ShopCountries countries;
    private final Clock clock;

    SalesExport(SalesExportQueries queries, PlanLimits limits, ShopCountries countries, Clock clock) {
        this.queries = queries;
        this.limits = limits;
        this.countries = countries;
        this.clock = clock;
    }

    /**
     * @throws ExportRejectedException offre sans export comptable, période invalide ou trop de lignes
     */
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> export(LocalDate from, LocalDate to, String language) {
        UUID shopId = ShopContext.require();
        if (!limits.includes(shopId, PlanLimits.ACCOUNTING)) {
            throw ExportRejectedException.featureUnavailable();
        }
        Country country = countries.of(shopId);
        var zone = country.timeZone();
        ExportPeriod period = ExportPeriod.of(from, to, LocalDate.now(clock.withZone(zone)));
        List<Operation> operations =
                queries.operations(shopId, period.start(zone), period.end(zone), ExportSheet.MAX_ROWS + 1);
        if (operations.size() > ExportSheet.MAX_ROWS) {
            throw ExportRejectedException.tooLarge();
        }
        var sheet = new ExportSheet(language, zone, country.currencyExponent());
        write(sheet, operations);
        return sheet.attachment(sheet.text("ventes", "sales"), period);
    }

    static void write(ExportSheet sheet, List<Operation> operations) {
        sheet.row(List.of(
                sheet.text("Date", "Date"),
                sheet.text("Opération", "Operation"),
                sheet.text("Commande", "Order"),
                sheet.text("Moyen de paiement", "Payment method"),
                sheet.text("Sous-total", "Subtotal"),
                sheet.text("Remise", "Discount"),
                sheet.text("Livraison", "Delivery"),
                sheet.text("Montant de la vente", "Sale amount"),
                sheet.text("Frais de paiement payés par le client", "Payment fees paid by the customer"),
                sheet.text("Total payé par le client", "Total paid by the customer"),
                sheet.text("Code promo", "Promo code"),
                sheet.text("Montant remboursé", "Refunded amount"),
                sheet.text("Mode de remboursement", "Refund method"),
                sheet.text("Devise", "Currency")));
        operations.forEach(o -> sheet.row(cells(sheet, o)));
    }

    /** Une vente et un remboursement ne remplissent pas les mêmes colonnes : chacune s'additionne sans doublon. */
    private static List<String> cells(ExportSheet sheet, Operation o) {
        boolean refund = o.status() == OrderStatus.REFUNDED;
        // Un transfert depuis le magasin rend toujours le prix entier.
        boolean fullPrice = refund && RefundMode.TRANSFER_FROM_STORE.name().equals(o.reason());
        return List.of(
                sheet.dayTime(o.at()),
                refund ? sheet.text("Remboursement", "Refund") : sheet.text("Vente", "Sale"),
                o.number(),
                method(sheet, o.paymentMethod()),
                refund ? "" : sheet.amount(o.subtotal()),
                refund ? "" : sheet.amount(o.discount()),
                refund ? "" : sheet.amount(o.delivery()),
                refund ? "" : sheet.amount(o.total()),
                refund ? "" : sheet.amount(o.fee()),
                refund ? "" : sheet.amount(o.payable()),
                refund || o.promoCode() == null ? "" : o.promoCode(),
                fullPrice ? sheet.amount(o.total()) : "",
                refund ? mode(sheet, o.reason()) : "",
                o.currency());
    }

    private static String method(ExportSheet sheet, PaymentMethod method) {
        return switch (method) {
            case WAVE -> "Wave";
            case CARD -> sheet.text("Carte", "Card");
            case CASH_ON_DELIVERY -> sheet.text("À la livraison", "Cash on delivery");
        };
    }

    private static String mode(ExportSheet sheet, String reason) {
        return RefundMode.TRANSFER_FROM_STORE.name().equals(reason)
                ? sheet.text("Transfert demandé depuis le magasin", "Transfer requested from the store")
                : sheet.text("Déclaré par le commerçant", "Declared by the merchant");
    }
}
