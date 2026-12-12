package ci.butiki.payments.jeko;

import java.net.URI;

/** Demande de paiement sur la page hébergée par Jèko ; la référence n'est jamais réutilisée. */
public record NewPaymentRequest(String reference, Money amount, PaymentMethod method, URI successUrl, URI errorUrl) {}
