package ci.butiki.jekosim;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Le magasin de Butiki existe dès le démarrage, avec une clé et un secret de webhook connus. */
class ButikiStoreTest extends SimTest {

    private static final Key KEY = new Key("sim-butiki-ci", "dev-seulement-a-remplacer");
    private static final String STORE = "00000000-0000-4000-8000-0000000000b2";
    private static final Merchant BUTIKI = new Merchant("00000000-0000-4000-8000-0000000000b1", KEY, null);

    @Test
    void storeExistsAtStartupAndAfterReset() throws Exception {
        assertThat(get("/partner_api/stores", KEY).body().at("/0/id").asString())
                .isEqualTo(STORE);

        assertThat(post("/sim/reset", null, null).status()).isEqualTo(204);

        assertThat(get("/partner_api/stores", KEY).body().at("/0/id").asString())
                .isEqualTo(STORE);
    }

    @Test
    void paymentsReceivedAreSignedWithItsSecret() throws Exception {
        paid(BUTIKI, 515_300, "P-abonnement-1");

        var webhook = nextWebhook();
        assertThat(webhook.event()).isEqualTo("TRANSACTION_COMPLETED");
        assertThat(webhook.signature()).isEqualTo(Webhooks.sign(webhook.body(), "whsec_sim_butiki_ci"));
        assertThat(balance(BUTIKI)).isPositive();
        assertThat(json(webhook.body()).at("/transactionDetails/reference").asString())
                .isEqualTo("P-abonnement-1");
    }
}
