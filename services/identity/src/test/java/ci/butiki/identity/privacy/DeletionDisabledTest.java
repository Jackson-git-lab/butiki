package ci.butiki.identity.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Sans réglage, la suppression est désactivée : aucune demande, et celles en base n'avancent pas. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DeletionDisabledTest {

    @Autowired
    AccountDeletions deletions;

    @Autowired
    AccountRepository accounts;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void nothingIsAcceptedNorExecuted() {
        Account account = accounts.save(Account.withEmail("sans-suppression@example.com"));

        assertThatThrownBy(() -> deletions.request(account.id()))
                .isInstanceOf(DeletionRejectedException.class)
                .hasMessage("UNAVAILABLE");
        jdbc.update("""
                insert into identity.privacy_requests
                    (id, account_id, status, requested_at, execute_at, cancel_token_hash)
                values (gen_random_uuid(), ?, 'REQUESTED', now(), now(), sha256(?::bytea))
                """, account.id(), account.id().toString());

        deletions.advance();

        assertThat(deletions.state(account.id()).available()).isFalse();
        assertThat(deletions.state(account.id()).request().status()).isEqualTo(AccountDeletions.Status.REQUESTED);
    }
}
