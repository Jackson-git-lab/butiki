package ci.butiki.payments.jeko;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpConnectTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Protections communes à tous les appels : limiteur de débit (partagé, la limite de Jèko vaut pour toute
 * l'entreprise), disjoncteur et nouveaux essais par opération, traduction des erreurs.
 *
 * <p>Une lecture est répétée sur toute panne passagère. Une écriture ne l'est que si Jèko n'a rien traité : connexion
 * non établie, ou 429 et 503 avec un {@code Retry-After} court.
 */
class JekoCalls {

    private static final Logger LOG = LoggerFactory.getLogger(JekoCalls.class);

    private static final Duration SHORT_WINDOW = Duration.ofSeconds(6);
    private static final Duration LONG_WINDOW = Duration.ofSeconds(60);
    private static final Pattern ERROR_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final JekoProperties properties;
    private final Clock clock;
    private final MeterRegistry meters;
    private final List<RateLimiter> limiters;
    private final CircuitBreakerRegistry breakers;

    private volatile Instant blockedUntil = Instant.MIN;

    JekoCalls(JekoProperties properties, Clock clock, MeterRegistry meters) {
        this.properties = properties;
        this.clock = clock;
        this.meters = meters;
        // Fenêtres fixes, plus courtes que celles de Jèko : une fenêtre glissante d'une minute en recouvre au plus 11
        // de 6 s, et cinq minutes au plus 6 d'une minute. La part de chacune garantit les deux limites.
        this.limiters = List.of(
                limiter("jeko-minute", properties.requestsPerMinute() / properties.instances() / 11, SHORT_WINDOW),
                limiter("jeko-5min", properties.requestsPerFiveMinutes() / properties.instances() / 6, LONG_WINDOW));
        this.breakers = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(20)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                // Un refus de Jèko (4xx) n'est pas une panne.
                .ignoreException(e -> e instanceof JekoException j && j.outcome() == JekoException.Outcome.REJECTED)
                .build());
    }

    private RateLimiter limiter(String name, int permits, Duration period) {
        return RateLimiter.of(
                name,
                RateLimiterConfig.custom()
                        .limitForPeriod(Math.max(1, permits))
                        .limitRefreshPeriod(period)
                        .timeoutDuration(properties.rateLimitWait())
                        .build());
    }

    /** Appel sans effet, ou dont la répétition donne le même résultat. */
    <T> T read(String operation, Supplier<T> call) {
        return execute(operation, call, JekoException::retryable);
    }

    <T> T write(String operation, Supplier<T> call) {
        return execute(operation, call, e -> e.retryable() && e.outcome() == JekoException.Outcome.NOT_SENT);
    }

    private <T> T execute(String operation, Supplier<T> call, java.util.function.Predicate<JekoException> retryIf) {
        Retry retry = Retry.of(
                operation,
                RetryConfig.<T>custom()
                        .maxAttempts(properties.maxAttempts())
                        .retryOnException(e -> e instanceof JekoException j && retryIf.test(j))
                        .intervalBiFunction((attempt, result) -> {
                            Duration asked = result.isLeft() && result.getLeft() instanceof JekoException j
                                    ? j.retryAfter()
                                    : null;
                            return asked != null
                                    ? asked.toMillis()
                                    : properties.retryWait().toMillis() * attempt;
                        })
                        .build());
        return retry.executeSupplier(() -> attempt(operation, call));
    }

    private <T> T attempt(String operation, Supplier<T> call) {
        if (clock.instant().isBefore(blockedUntil)) {
            throw JekoException.notSent("rate-limit-block");
        }
        if (!limiters.stream().allMatch(RateLimiter::acquirePermission)) {
            throw JekoException.notSent("rate-limited");
        }
        CircuitBreaker breaker = breakers.circuitBreaker(operation);
        try {
            T result = breaker.executeSupplier(() -> translate(call));
            count(operation, "success");
            return result;
        } catch (CallNotPermittedException e) {
            throw JekoException.notSent("circuit-open");
        } catch (JekoException e) {
            count(operation, e.outcome().name().toLowerCase(Locale.ROOT));
            throw e;
        }
    }

    private void count(String operation, String outcome) {
        meters.counter("butiki.jeko.requests", "operation", operation, "outcome", outcome)
                .increment();
    }

    private <T> T translate(Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException e) {
            throw fromResponse(e);
        } catch (RestClientException e) {
            throw fromIo(e);
        }
    }

    private JekoException fromResponse(RestClientResponseException e) {
        // La cause n'est pas chaînée : son message reprend le corps de la réponse.
        int status = e.getStatusCode().value();
        String errorId = errorId(e);
        Duration retryAfter = retryAfter(e.getResponseHeaders());
        boolean shortWait = retryAfter != null && retryAfter.compareTo(properties.maxRetryAfter()) <= 0;
        if (status == 429) {
            if (!shortWait) {
                Duration block = retryAfter != null && retryAfter.compareTo(properties.rateLimitBlock()) > 0
                        ? retryAfter
                        : properties.rateLimitBlock();
                blockedUntil = clock.instant().plus(block);
                LOG.error("Limite d'appels de Jèko dépassée : plus aucun appel pendant {}", block);
            }
            return new JekoException(JekoException.Outcome.NOT_SENT, status, errorId, shortWait, retryAfter, null);
        }
        if (status == 503 && (retryAfter != null || "withdrawals_disabled".equals(errorId))) {
            return new JekoException(JekoException.Outcome.NOT_SENT, status, errorId, shortWait, retryAfter, null);
        }
        if (status >= 500) {
            return new JekoException(JekoException.Outcome.UNKNOWN, status, errorId, true, null, null);
        }
        return new JekoException(JekoException.Outcome.REJECTED, status, errorId, false, null, null);
    }

    private static JekoException fromIo(RestClientException e) {
        for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof HttpConnectTimeoutException) {
                return new JekoException(JekoException.Outcome.NOT_SENT, 0, "connect-failed", true, null, cause);
            }
            if (cause instanceof IOException) {
                return new JekoException(JekoException.Outcome.UNKNOWN, 0, "io-error", true, null, cause);
            }
        }
        return JekoException.unreadable("unreadable-response");
    }

    private static String errorId(RestClientResponseException e) {
        try {
            ErrorBody body = e.getResponseBodyAs(ErrorBody.class);
            if (body != null && body.id() != null && ERROR_ID.matcher(body.id()).matches()) {
                return body.id();
            }
        } catch (RuntimeException unreadable) {
            LOG.debug("Corps d'erreur de Jèko illisible");
        }
        return "http-" + e.getStatusCode().value();
    }

    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null || !value.strip().matches("\\d{1,6}")) {
            return null;
        }
        return Duration.ofSeconds(Long.parseLong(value.strip()));
    }

    private record ErrorBody(String id) {}
}
