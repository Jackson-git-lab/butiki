package ci.butiki.identity.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {

    @Test
    void newAccountIsActiveCustomerInFrench() {
        Account account = Account.withPhone("07 12 34 56 78");

        assertThat(account.phone()).contains("+2250712345678");
        assertThat(account.isActive()).isTrue();
        assertThat(account.locale()).isEqualTo("fr");
        assertThat(account.globalRoles()).containsExactly(Role.CUSTOMER);
    }

    @Test
    void changingPhoneRequiresNewVerification() {
        Account account = Account.withPhone("0712345678");
        account.markPhoneVerified(Instant.now());

        account.changePhone("07 12 34 56 78");
        assertThat(account.isPhoneVerified()).as("même numéro, autre saisie").isTrue();

        account.changePhone("0501020304");
        assertThat(account.isPhoneVerified()).isFalse();
    }

    @Test
    void platformRolesOnlyForButikiTeam() {
        Account account = Account.withEmail("support@butiki.ci");

        account.assignPlatformRole(Role.SUPPORT);
        assertThat(account.globalRoles()).containsExactlyInAnyOrder(Role.CUSTOMER, Role.SUPPORT);

        assertThatIllegalArgumentException().isThrownBy(() -> account.assignPlatformRole(Role.SHOP_OWNER));
        account.assignPlatformRole(null);
        assertThat(account.globalRoles()).containsExactly(Role.CUSTOMER);
    }

    @Test
    void membershipsOnlyTakeShopRoles() {
        ShopMembership membership = ShopMembership.staff(UUID.randomUUID(), UUID.randomUUID());

        membership.changeRole(Role.SHOP_OWNER);
        assertThat(membership.role()).isEqualTo(Role.SHOP_OWNER);
        assertThatIllegalArgumentException().isThrownBy(() -> membership.changeRole(Role.ADMIN));
        assertThatIllegalArgumentException().isThrownBy(() -> membership.changeRole(Role.CUSTOMER));
    }

    @Test
    void onlyFrenchAndEnglish() {
        Account account = Account.withEmail("awa@exemple.ci");
        account.changeLocale("en");
        assertThat(account.locale()).isEqualTo("en");
        assertThatIllegalArgumentException().isThrownBy(() -> account.changeLocale("es"));
    }
}
