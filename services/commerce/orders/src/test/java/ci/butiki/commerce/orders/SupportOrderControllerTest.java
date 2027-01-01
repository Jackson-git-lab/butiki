package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderSearch;
import ci.butiki.security.PlatformAccess;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** La sécurité de méthode, sans serveur ni base : seule l'équipe, second facteur saisi, atteint la vue support. */
class SupportOrderControllerTest {

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class Security {

        static final SupportOrders ORDERS = mock(SupportOrders.class);

        @Bean
        PlatformAccess platformAccess() {
            return new PlatformAccess();
        }

        @Bean
        SupportOrderController controller() {
            return new SupportOrderController(ORDERS);
        }
    }

    private final SupportOrderSearch search = new SupportOrderSearch(UUID.randomUUID(), null, null);

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyTheTeamWithTheSecondFactorGetsIn() {
        try (var context = new AnnotationConfigApplicationContext(Security.class)) {
            var controller = context.getBean(SupportOrderController.class);
            for (Jwt intruder : List.of(
                    signIn("ROLE_CUSTOMER", "mfa"),
                    signIn("ROLE_SHOP_OWNER", "mfa"),
                    signIn("ROLE_SHOP_STAFF", "mfa"),
                    signIn("ROLE_SUPPORT", "otp"),
                    signIn("ROLE_ADMIN", "otp"))) {
                authenticate(intruder);
                assertThatThrownBy(() -> controller.searchSupportOrders(search, intruder))
                        .isInstanceOf(AccessDeniedException.class);
                assertThatThrownBy(() -> controller.readSupportOrder(UUID.randomUUID(), UUID.randomUUID(), intruder))
                        .isInstanceOf(AccessDeniedException.class);
            }
            verifyNoInteractions(Security.ORDERS);

            Jwt support = signIn("ROLE_SUPPORT", "mfa");
            authenticate(support);
            var response = controller.searchSupportOrders(search, support);

            assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
            verify(Security.ORDERS).search(search, UUID.fromString(support.getSubject()));
        }
    }

    private static Jwt signIn(String role, String amr) {
        return Jwt.withTokenValue("jeton")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("amr", List.of(amr))
                .claim("role", role)
                .build();
    }

    private static void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(
                        jwt, AuthorityUtils.createAuthorityList(jwt.getClaimAsString("role"))));
    }
}
