package ci.butiki.payments.account;

import io.swagger.v3.oas.annotations.media.Schema;
import java.net.URI;

/** État du compte ; aucune clé ni aucun identifiant Jèko ne sort du service. */
record PaymentAccountResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AccountStatus status,
        /** Numéro Wave des reversements, masqué. */
        String payoutNumberMasked,
        /** Page de vérification d'identité à ouvrir, seulement quand elle vient d'être demandée. */
        URI complianceUrl) {

    static final PaymentAccountResponse NOT_STARTED = new PaymentAccountResponse(AccountStatus.NOT_STARTED, null, null);

    static PaymentAccountResponse of(MerchantAccount account, URI complianceUrl) {
        return new PaymentAccountResponse(account.status, account.payoutNumberMasked, complianceUrl);
    }
}
