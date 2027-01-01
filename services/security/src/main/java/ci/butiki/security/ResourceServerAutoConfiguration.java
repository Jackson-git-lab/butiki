package ci.butiki.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Fait de chaque service un serveur de ressources : il vérifie lui-même la signature des jetons avec la clé publique
 * d'Identité, sans l'appeler à chaque requête (les clés sont mises en cache).
 *
 * <p>Tout est fermé par défaut ; un service ouvre ses chemins publics avec {@code butiki.security.public-paths}. Les
 * rôles du jeton deviennent des autorités {@code ROLE_*}, utilisables avec {@code @PreAuthorize("hasRole('ADMIN')")}.
 *
 * <p>Les chemins de {@code butiki.security.optional-auth-paths} sont ouverts à tous, mais le jeton y est lu quand il
 * est présent : le service sait alors qui appelle. Un jeton présent et invalide y est refusé (401), jamais traité
 * comme un invité.
 *
 * <p>Les requêtes qui modifient quelque chose doivent aussi porter le jeton CSRF ({@link CsrfProtection}), chemins
 * publics compris : sinon un autre site pourrait, par exemple, connecter le visiteur à un compte de l'attaquant.
 */
@AutoConfiguration(
        beforeName = "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(ResourceServerProperties.class)
@EnableWebSecurity
@EnableMethodSecurity
public class ResourceServerAutoConfiguration {

    /** Toujours ouverts : sondes de santé, métriques pour Prometheus, documentation OpenAPI. */
    static final List<String> ALWAYS_PUBLIC = List.of(
            "/actuator/health/**",
            "/actuator/info",
            "/actuator/prometheus",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/error");

    public static final String ROLES = "roles";

    /** Vrai tant que le second facteur du compte n'a pas été saisi dans la session ; absent sinon. */
    public static final String MFA_PENDING = "mfa_pending";

    @Bean
    @ConditionalOnMissingBean
    SecurityFilterChain resourceServerFilterChain(HttpSecurity http, ResourceServerProperties properties)
            throws Exception {
        RequestMatcher publicPaths = publicPaths(properties);
        RequestMatcher optionalAuthPaths = optionalAuthPaths(properties);
        var problems = new ProblemResponses();
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(ROLES);
        roles.setAuthorityPrefix("ROLE_");
        var authentication = new JwtAuthenticationConverter();
        authentication.setJwtGrantedAuthoritiesConverter(roles);

        http.authorizeHttpRequests(auth -> auth.requestMatchers(publicPaths, optionalAuthPaths)
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        server -> server.bearerTokenResolver(new AccessTokenResolver(publicPaths, optionalAuthPaths))
                                .jwt(jwt -> jwt.jwtAuthenticationConverter(authentication))
                                .authenticationEntryPoint(problems)
                                .accessDeniedHandler(problems))
                .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                // Aucun état côté serveur : chaque requête porte son jeton.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                // En plus des cookies SameSite=Lax : jeton CSRF en double envoi, filtre posé à la main (voir
                // CsrfProtection), avant la lecture du jeton d'accès.
                .csrf(csrf -> csrf.disable())
                .addFilterBefore(
                        CsrfProtection.filter(properties.csrf(), optionalAuthPaths, problems),
                        BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Vérifie signature (RS256 uniquement), expiration, émetteur et audience. Si l'application fournit ses clés
     * ({@link JWKSource}, cas d'Identité), elles sont utilisées directement ; sinon elles sont lues au JWKS.
     */
    @Bean
    @ConditionalOnMissingBean
    JwtDecoder jwtDecoder(ResourceServerProperties properties, ObjectProvider<JWKSource<SecurityContext>> localKeys) {
        JWKSource<SecurityContext> keys = localKeys.getIfAvailable();
        NimbusJwtDecoder decoder;
        if (keys != null) {
            var processor = new DefaultJWTProcessor<SecurityContext>();
            processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, keys));
            // Les contrôles de dates et d'émetteur sont faits par Spring, ci-dessous.
            processor.setJWTClaimsSetVerifier((claims, context) -> {});
            decoder = new NimbusJwtDecoder(processor);
        } else {
            decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri()).build();
        }
        decoder.setJwtValidator(validator(properties));
        return decoder;
    }

    @Bean
    @ConditionalOnMissingBean
    ShopAccess shopAccess() {
        return new ShopAccess();
    }

    @Bean
    @ConditionalOnMissingBean
    PlatformAccess platformAccess() {
        return new PlatformAccess();
    }

    /** Applique {@link RecentAuth} sur les contrôleurs qui la portent. */
    @Bean
    WebMvcConfigurer recentAuthConfigurer(ObjectProvider<Clock> clock) {
        var interceptor = new RecentAuthInterceptor(clock.getIfAvailable(Clock::systemUTC));
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(interceptor);
            }
        };
    }

    static OAuth2TokenValidator<Jwt> validator(ResourceServerProperties properties) {
        OAuth2TokenValidator<Jwt> audience =
                new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains(properties.audience()));
        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audience);
    }

    static RequestMatcher publicPaths(ResourceServerProperties properties) {
        List<RequestMatcher> matchers = new ArrayList<>();
        for (String path : ALWAYS_PUBLIC) {
            matchers.add(PathPatternRequestMatcher.pathPattern(path));
        }
        for (String path : properties.publicPaths()) {
            matchers.add(PathPatternRequestMatcher.pathPattern(path));
        }
        return new OrRequestMatcher(matchers);
    }

    static RequestMatcher optionalAuthPaths(ResourceServerProperties properties) {
        List<RequestMatcher> matchers = new ArrayList<>();
        for (String path : properties.optionalAuthPaths()) {
            matchers.add(PathPatternRequestMatcher.pathPattern(path));
        }
        // Sans chemin configuré, aucune requête ne correspond : OrRequestMatcher refuse une liste vide.
        if (matchers.isEmpty()) {
            return request -> false;
        }
        return new OrRequestMatcher(matchers);
    }
}
