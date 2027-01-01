package ci.butiki.identity.team;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** Ce qui part après une invitation, et ce qui ne part pas. */
class TeamNoticesTest {

    private static final String LINK = "https://pro.butiki.ci/invitation#jeton";

    private final MailSender mail = mock(MailSender.class);
    private final SmsSender sms = mock(SmsSender.class);

    @SuppressWarnings("unchecked")
    private TeamNotices notices(boolean smsEnabled) {
        ObjectProvider<SmsSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sms);
        when(sms.available()).thenReturn(true);
        return new TeamNotices(
                mail,
                provider,
                new TeamProperties(
                        Duration.ofDays(7), 10, Duration.ofSeconds(60), 3, 30, 20, smsEnabled, "https://pro"));
    }

    @Test
    void anEmailCarriesTheLink() {
        boolean sent = notices(false).invited("awa@example.com", null, "Chez Awa", StaffProfile.SELLER, LINK, false);

        assertThat(sent).isTrue();
        verify(mail).send(eq("awa@example.com"), eq("Invitation à rejoindre Chez Awa"), contains(LINK));
    }

    @Test
    void aPhoneInviteeGetsNoSmsUnlessEnabled() {
        assertThat(notices(false).invited(null, "+2250701020304", "Chez Awa", StaffProfile.SELLER, LINK, false))
                .isFalse();
        verify(sms, never()).send(any(), any());

        assertThat(notices(true).invited(null, "+2250701020304", "Chez Awa", StaffProfile.SELLER, LINK, false))
                .isTrue();
        verify(sms).send(eq("+2250701020304"), contains(LINK));
    }

    @Test
    void aFailingMailServerDoesNotFailTheInvitation() {
        doThrow(new IllegalStateException("smtp")).when(mail).send(any(), any(), any());

        assertThat(notices(false).invited("awa@example.com", null, "Chez Awa", StaffProfile.MANAGER, LINK, true))
                .isFalse();
    }

    @Test
    void contactsAreMaskedInThePreview() {
        assertThat(Invitations.maskEmail("awa.kone@example.com")).isEqualTo("a***@example.com");
        assertThat(Invitations.maskPhone("+2250701020304")).isEqualTo("+225******04");
    }
}
