package ci.butiki.commerce.shop;

import static ci.butiki.commerce.tenancy.PlanLimits.CUSTOM_DOMAIN;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Domaines personnalisés d'une boutique : saisie, contrôle DNS, domaine principal, suppression et lectures publiques.
 * Un domaine prouvé n'est servi et annoncé que tant que l'offre le comprend.
 */
@Service
class CustomDomains {

    static final String FAILING_EVENT = "commerce.shop.domain-failing";
    static final int MAX_PER_SHOP = 2;

    /** Un domaine en échec reste servi ce temps-là, puis il est désactivé. */
    static final Duration GRACE = Duration.ofDays(7);

    private final CustomDomainStore store;
    private final DomainCheck check;
    private final TransactionTemplate transactions;
    private final JdbcTemplate jdbc;
    private final ShopRepository shops;
    private final ShopOutbox outbox;
    private final ApplicationEventPublisher events;
    private final ObjectProvider<PlanLimits> plans;
    private final Clock clock;
    private final String rootDomain;
    private final List<String> addresses;
    private final SecureRandom random = new SecureRandom();

    CustomDomains(
            CustomDomainStore store,
            DomainCheck check,
            TransactionTemplate transactions,
            JdbcTemplate jdbc,
            ShopRepository shops,
            ShopOutbox outbox,
            ApplicationEventPublisher events,
            ObjectProvider<PlanLimits> plans,
            Clock clock,
            ShopProperties shopProperties,
            CustomDomainProperties properties) {
        this.store = store;
        this.check = check;
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.shops = shops;
        this.outbox = outbox;
        this.events = events;
        this.plans = plans;
        this.clock = clock;
        this.rootDomain = shopProperties.rootDomain().toLowerCase(Locale.ROOT);
        this.addresses = properties.addresses();
    }

    /** Nom vers lequel un CNAME doit pointer ({@code boutiques} est un sous-domaine réservé). */
    static String cnameTarget(String rootDomain) {
        return "boutiques." + rootDomain.toLowerCase(Locale.ROOT);
    }

    DomainsResponse overview(UUID shopId) {
        return inShop(shopId, () -> {
            List<CustomDomain> domains = store.list(shopId);
            Optional<CustomDomain> primary = effectivePrimary(domains);
            return new DomainsResponse(
                    entitled(shopId),
                    cnameTarget(rootDomain),
                    addresses,
                    domains.stream()
                            .map(domain -> CustomDomainResponse.of(
                                    domain,
                                    primary.map(p -> p.id().equals(domain.id())).orElse(domain.primary())))
                            .toList());
        });
    }

    void add(UUID shopId, String input) {
        String host = DomainNames.normalize(input, rootDomain).orElseThrow(CustomDomainRejectedException::invalid);
        inShop(shopId, () -> {
            requireOpenShop(shopId);
            requireFeature(shopId);
            List<CustomDomain> domains = store.list(shopId);
            if (domains.stream().anyMatch(domain -> domain.host().equals(host))) {
                throw CustomDomainRejectedException.alreadyAdded();
            }
            if (domains.size() >= MAX_PER_SHOP) {
                throw CustomDomainRejectedException.limitReached();
            }
            byte[] token = new byte[16];
            random.nextBytes(token);
            store.insert(
                    shopId, Ids.next(), host, domains.isEmpty(), HexFormat.of().formatHex(token), now());
            return null;
        });
    }

    /** Contrôle demandé par le propriétaire. */
    void verify(UUID shopId, UUID domainId) {
        inShop(shopId, () -> {
            requireOpenShop(shopId);
            requireFeature(shopId);
            return null;
        });
        if (!recheck(shopId, domainId)) {
            throw CustomDomainRejectedException.unknown();
        }
    }

    /**
     * Interroge le DNS (hors transaction) puis enregistre le résultat.
     *
     * @return faux si le domaine n'existe pas ou plus
     */
    boolean recheck(UUID shopId, UUID domainId) {
        Optional<CustomDomain> before = inShop(shopId, () -> store.lock(shopId, domainId));
        if (before.isEmpty()) {
            return false;
        }
        List<DomainProblem> problems =
                check.check(before.get().host(), before.get().token());
        try {
            apply(shopId, domainId, problems);
        } catch (DataIntegrityViolationException taken) {
            // L'unicité des domaines servis : une autre boutique le sert.
            apply(shopId, domainId, List.of(DomainProblem.TAKEN));
        }
        return true;
    }

    void makePrimary(UUID shopId, UUID domainId) {
        inShop(shopId, () -> {
            requireOpenShop(shopId);
            requireFeature(shopId);
            CustomDomain domain = store.lock(shopId, domainId).orElseThrow(CustomDomainRejectedException::unknown);
            if (!domain.status().served()) {
                throw CustomDomainRejectedException.notServed();
            }
            store.makePrimary(shopId, domainId);
            events.publishEvent(new ShopChanged(shopId));
            return null;
        });
    }

    /** Toujours permis, même après la perte de l'offre. */
    void remove(UUID shopId, UUID domainId) {
        inShop(shopId, () -> {
            CustomDomain domain = store.lock(shopId, domainId).orElseThrow(CustomDomainRejectedException::unknown);
            store.delete(shopId, domainId);
            if (domain.primary()) {
                store.list(shopId).stream().findFirst().ifPresent(other -> store.makePrimary(shopId, other.id()));
            }
            events.publishEvent(new ShopChanged(shopId));
            return null;
        });
    }

    /** Le domaine principal servi, tant que l'offre le comprend. Lu dans la base, jamais dans la requête. */
    Optional<String> primaryHost(UUID shopId) {
        return inShop(
                shopId,
                () -> effectivePrimary(store.list(shopId))
                        .filter(domain -> entitled(shopId))
                        .map(CustomDomain::host));
    }

    /** La boutique qui sert ce domaine. Sans boutique courante. */
    Optional<UUID> shopServing(String host) {
        Optional<String> name = DomainNames.normalize(host, rootDomain).filter(host::equalsIgnoreCase);
        return name.flatMap(value -> transactions.execute(tx -> store.shopServing(value)));
    }

    boolean entitledShop(UUID shopId) {
        return inShop(shopId, () -> entitled(shopId));
    }

    List<CustomDomainStore.Key> dueForCheck(Instant checkedBefore) {
        return transactions.execute(tx -> store.dueForCheck(checkedBefore));
    }

    /** Vrai si la boutique est fermée : ses domaines ne sont plus contrôlés. */
    boolean closed(UUID shopId) {
        return inShop(
                shopId,
                () -> shops.findById(shopId)
                        .map(shop -> shop.getStatus() == ShopStatus.CLOSED)
                        .orElse(true));
    }

    private void apply(UUID shopId, UUID domainId, List<DomainProblem> problems) {
        inShop(shopId, () -> {
            store.lock(shopId, domainId).ifPresent(domain -> {
                Instant at = now();
                CustomDomain next = next(domain, problems, at);
                store.update(next);
                if (next.status() == domain.status()) {
                    return;
                }
                if (next.status() == CustomDomainStatus.FAILING) {
                    announceFailure(next);
                }
                events.publishEvent(new ShopChanged(shopId));
            });
            return null;
        });
    }

    /** L'état après un contrôle. Une panne du résolveur ne change rien et ne reporte pas le prochain essai. */
    static CustomDomain next(CustomDomain domain, List<DomainProblem> problems, Instant at) {
        CustomDomainStatus status = domain.status();
        Instant verifiedAt = domain.verifiedAt();
        Instant failingSince = domain.failingSince();
        Instant checkedAt = at;
        if (problems.contains(DomainProblem.RESOLVER_UNAVAILABLE)) {
            checkedAt = domain.lastCheckedAt();
        } else if (problems.isEmpty()) {
            status = CustomDomainStatus.ACTIVE;
            verifiedAt = verifiedAt == null ? at : verifiedAt;
            failingSince = null;
        } else if (status == CustomDomainStatus.ACTIVE) {
            status = CustomDomainStatus.FAILING;
            failingSince = at;
        } else if (status == CustomDomainStatus.FAILING && !at.isBefore(failingSince.plus(GRACE))) {
            status = CustomDomainStatus.DISABLED;
            failingSince = null;
        }
        return new CustomDomain(
                domain.shopId(),
                domain.id(),
                domain.host(),
                domain.primary(),
                status,
                domain.token(),
                verifiedAt,
                checkedAt,
                failingSince,
                problems);
    }

    /** Le principal choisi s'il est servi, sinon le plus ancien domaine servi. */
    static Optional<CustomDomain> effectivePrimary(List<CustomDomain> domains) {
        return domains.stream()
                .filter(domain -> domain.status().served() && domain.primary())
                .findFirst()
                .or(() -> domains.stream()
                        .filter(domain -> domain.status().served())
                        .findFirst());
    }

    /** Le contact vient des informations légales, obligatoires pour publier. */
    private void announceFailure(CustomDomain domain) {
        shops.findById(domain.shopId())
                .ifPresent(shop -> shop.getLegal()
                        .filter(legal -> legal.phone() != null)
                        .ifPresent(legal -> {
                            Map<String, Object> merchant = new LinkedHashMap<>();
                            merchant.put("phone", legal.phone());
                            if (legal.email() != null) {
                                merchant.put("email", legal.email());
                            }
                            Map<String, Object> data = new LinkedHashMap<>();
                            data.put("shopName", shop.getName());
                            data.put("shopCountry", shop.getCountry().code());
                            data.put("host", domain.host());
                            data.put(
                                    "disabledFrom",
                                    domain.failingSince().plus(GRACE).toString());
                            data.put("merchant", merchant);
                            outbox.publish(shop.getId(), FAILING_EVENT, data, domain.failingSince());
                        }));
    }

    private void requireOpenShop(UUID shopId) {
        // Verrou de la boutique : deux saisies simultanées ne dépassent pas le maximum.
        jdbc.queryForList("select id from shop.shops where id = ? for update", UUID.class, shopId);
        Shop shop = shops.findById(shopId).orElseThrow(ShopSettings.ShopNotFoundException::new);
        if (shop.getStatus() == ShopStatus.CLOSED) {
            throw new ShopRejectedException(ShopRejectedException.Reason.CLOSED);
        }
    }

    private void requireFeature(UUID shopId) {
        if (!entitled(shopId)) {
            throw CustomDomainRejectedException.featureUnavailable();
        }
    }

    /** Dans une transaction de la boutique. */
    private boolean entitled(UUID shopId) {
        return plans.getObject().includes(shopId, CUSTOM_DOMAIN);
    }

    private <T> T inShop(UUID shopId, Supplier<T> work) {
        return ShopContext.run(shopId, () -> transactions.execute(tx -> work.get()));
    }

    /** À la précision de la base. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
