package ci.butiki.commerce.subscriptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(
        assignableTypes = {
            SubscriptionController.class,
            PublicPlanController.class,
            ManualPeriodController.class,
            SubscriptionCheckoutController.class,
            PublicRenewalController.class,
            InvoiceController.class,
            AdminPlanController.class
        })
class SubscriptionErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(SubscriptionRejectedException e) {
        var spec = switch (e.reason()) {
            case NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "subscription.not-found", "Abonnement introuvable");
            case INVALID_COUNTRY -> new Spec(HttpStatus.BAD_REQUEST, "plans.country-invalid", "Pays inconnu");
            case INVALID_MANUAL_PERIOD ->
                new Spec(HttpStatus.BAD_REQUEST, "subscription.manual-period-invalid", "Période hors ligne invalide");
            case CLOSED -> new Spec(HttpStatus.CONFLICT, "subscription.closed", "Boutique fermée");
            case PAYMENT_UNAVAILABLE ->
                new Spec(HttpStatus.CONFLICT, "subscription.payment-unavailable", "Paiement en ligne indisponible");
            case NOT_DUE -> new Spec(HttpStatus.CONFLICT, "subscription.not-due", "Rien à payer pour le moment");
            case AMOUNT_CHANGED ->
                new Spec(HttpStatus.CONFLICT, "subscription.amount-changed", "Le montant de l'échéance a changé");
            case CHECKOUT_INVALID ->
                new Spec(HttpStatus.BAD_REQUEST, "subscription.checkout-invalid", "Demande de paiement invalide");
            case NO_CHECKOUT -> new Spec(HttpStatus.NOT_FOUND, "subscription.no-checkout", "Aucun paiement demandé");
            case INVOICE_NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "invoice.not-found", "Facture introuvable");
            case INVOICE_PENDING ->
                new Spec(HttpStatus.CONFLICT, "invoice.pdf-pending", "Le PDF de la facture n'est pas encore prêt");
            case INVALID_PLAN_CHANGE ->
                new Spec(HttpStatus.BAD_REQUEST, "plans.change-invalid", "Changement d'offre invalide");
            case PLAN_NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "plans.not-found", "Offre introuvable");
            case PRICE_NOTICE -> new Spec(HttpStatus.BAD_REQUEST, "plans.notice-too-short", "Préavis trop court");
            case PRICE_EXISTS ->
                new Spec(HttpStatus.CONFLICT, "plans.price-exists", "Un prix existe déjà à cette date");
            case PLAN_WITHOUT_PRICE -> new Spec(HttpStatus.CONFLICT, "plans.no-price", "Offre sans prix");
            case DEFAULT_PLAN -> new Spec(HttpStatus.CONFLICT, "plans.default-plan", "Offre par défaut");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        return ResponseEntity.status(spec.status()).body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
