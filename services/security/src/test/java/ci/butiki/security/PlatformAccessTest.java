package ci.butiki.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class PlatformAccessTest {

    private final PlatformAccess access = new PlatformAccess();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(List<String> roles, List<String> amr) {
        var builder =
                Jwt.withTokenValue("t").header("alg", "RS256").subject("a").issuedAt(Instant.now());
        builder.expiresAt(Instant.now().plusSeconds(60));
        if (amr != null) {
            builder.claim("amr", amr);
        }
        Jwt jwt = builder.build();
        var authorities =
                roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, authorities));
    }

    @Test
    void adminNeedsTheRoleAndTheSecondFactor() {
        signIn(List.of("CUSTOMER", "ADMIN"), List.of("sms", "otp", "mfa"));
        assertThat(access.admin()).isTrue();
        assertThat(access.staff()).isTrue();
    }

    @Test
    void supportIsStaffButNotAdmin() {
        signIn(List.of("CUSTOMER", "SUPPORT"), List.of("sms", "otp", "mfa"));
        assertThat(access.staff()).isTrue();
        assertThat(access.admin()).isFalse();
    }

    @Test
    void roleWithoutSecondFactorIsRefused() {
        signIn(List.of("CUSTOMER", "ADMIN"), List.of("sms"));
        assertThat(access.admin()).isFalse();
        signIn(List.of("CUSTOMER", "ADMIN"), null);
        assertThat(access.staff()).isFalse();
    }

    @Test
    void shopRolesAreNotStaff() {
        signIn(List.of("CUSTOMER", "SHOP_OWNER"), List.of("sms", "otp", "mfa"));
        assertThat(access.staff()).isFalse();
    }

    @Test
    void nobodyIsNotStaff() {
        assertThat(access.staff()).isFalse();
        assertThat(access.admin()).isFalse();
    }
}
