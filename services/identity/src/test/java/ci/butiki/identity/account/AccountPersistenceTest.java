package ci.butiki.identity.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;

import ci.butiki.identity.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Les règles que la base doit garantir, même si l'application se trompe. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccountPersistenceTest {

    @Autowired
    AccountRepository accounts;

    @Autowired
    ShopMembershipRepository memberships;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("delete from identity.accounts");
    }

    @Test
    void savesAndFindsByNormalizedPhone() {
        Account saved = accounts.save(Account.withPhone("07 12 34 56 78"));

        assertThat(saved.id()).isNotNull();
        assertThat(saved.id().version()).as("UUID v7").isEqualTo(7);
        assertThat(saved.createdAt()).isNotNull();
        assertThat(accounts.findByPhone(PhoneNumbers.normalize("0712345678")))
                .get()
                .extracting(Account::id)
                .isEqualTo(saved.id());
    }

    @Test
    void updateRefreshesUpdatedAtAndVersion() {
        Account account = accounts.saveAndFlush(Account.withEmail("awa@exemple.ci"));
        var before = account.updatedAt();

        account.rename("Awa Koné");
        Account updated = accounts.saveAndFlush(account);

        assertThat(updated.updatedAt()).isAfter(before);
        assertThat(jdbc.queryForObject("select version from identity.accounts where id = ?", Long.class, updated.id()))
                .isEqualTo(1L);
    }

    @Test
    void phoneIsUnique() {
        accounts.saveAndFlush(Account.withPhone("0712345678"));

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> accounts.saveAndFlush(Account.withPhone("+225 07 12 34 56 78")));
    }

    @Test
    void emailIsUniqueWhateverTheCase() {
        accounts.saveAndFlush(Account.withEmail("awa@exemple.ci"));

        assertThat(accounts.existsByEmail(Emails.normalize("AWA@Exemple.ci"))).isTrue();
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> accounts.saveAndFlush(Account.withEmail("AWA@exemple.ci")));
    }

    @Test
    void databaseRejectsAccountWithoutContactOrBadFormats() {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .as("ni téléphone ni e-mail")
                .isThrownBy(() -> jdbc.update("insert into identity.accounts (id) values (gen_random_uuid())"));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .as("téléphone hors E.164")
                .isThrownBy(() -> jdbc.update(
                        "insert into identity.accounts (id, phone) values (gen_random_uuid(), '0712345678')"));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .as("e-mail avec majuscules")
                .isThrownBy(() -> jdbc.update(
                        "insert into identity.accounts (id, email) values (gen_random_uuid(), 'Awa@exemple.ci')"));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .as("rôle de boutique comme rôle de plateforme")
                .isThrownBy(() -> jdbc.update("insert into identity.accounts (id, email, platform_role)"
                        + " values (gen_random_uuid(), 'a@exemple.ci', 'SHOP_OWNER')"));
    }

    @Test
    void accountBelongsToSeveralShopsWithOneOwnerEach() {
        Account owner = accounts.save(Account.withPhone("0712345678"));
        Account employee = accounts.save(Account.withPhone("0501020304"));
        UUID shopA = UUID.randomUUID();
        UUID shopB = UUID.randomUUID();

        memberships.saveAndFlush(ShopMembership.owner(shopA, owner.id()));
        memberships.saveAndFlush(ShopMembership.staff(shopA, employee.id()));
        memberships.saveAndFlush(ShopMembership.owner(shopB, employee.id()));

        assertThat(memberships.findByIdAccountId(employee.id()))
                .extracting(ShopMembership::shopId, ShopMembership::role)
                .containsExactlyInAnyOrder(tuple(shopA, Role.SHOP_STAFF), tuple(shopB, Role.SHOP_OWNER));
        assertThat(memberships.findByIdShopIdOrderByCreatedAt(shopA)).hasSize(2);

        Account other = accounts.save(Account.withEmail("autre@exemple.ci"));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .as("deux propriétaires pour la même boutique")
                .isThrownBy(() -> memberships.saveAndFlush(ShopMembership.owner(shopA, other.id())));
    }

    @Test
    void deletingAccountRemovesItsMemberships() {
        Account owner = accounts.save(Account.withPhone("0712345678"));
        memberships.saveAndFlush(ShopMembership.owner(UUID.randomUUID(), owner.id()));

        accounts.deleteById(owner.id());
        accounts.flush();

        assertThat(memberships.findByIdAccountId(owner.id())).isEmpty();
    }
}
