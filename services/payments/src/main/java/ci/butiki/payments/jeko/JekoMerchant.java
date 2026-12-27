package ci.butiki.payments.jeko;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Appels faits avec la clé plateforme d'un marchand, limitée à son magasin dédié. */
public interface JekoMerchant {

    /** Magasins visibles avec la clé : pour une clé plateforme, le seul magasin dédié. */
    List<Store> stores(ApiCredentials credentials);

    PaymentRequest createPaymentRequest(MerchantKey key, NewPaymentRequest request);

    PaymentRequest paymentRequest(MerchantKey key, String id);

    Contact createContact(MerchantKey key, NewContact contact);

    /** @throws TransferAlreadyExistsException si la référence a déjà servi */
    Transfer createTransfer(MerchantKey key, NewTransfer transfer);

    /** Un transfert connu par son identifiant. */
    Transfer transfer(MerchantKey key, String id);

    /**
     * Cherche un reversement par sa référence dans les transactions du magasin, depuis {@code since}.
     *
     * @return vide seulement si toute la liste a été lue sans le trouver ; sinon {@link JekoException}
     */
    Optional<Transaction> findTransfer(MerchantKey key, String reference, LocalDate since);

    /**
     * Encaissements et transferts du magasin depuis {@code from} ; Jèko ne remonte pas à plus de 90 jours.
     *
     * @return la liste entière ; sinon {@link JekoException}
     */
    List<StatementLine> statement(MerchantKey key, LocalDate from);
}
