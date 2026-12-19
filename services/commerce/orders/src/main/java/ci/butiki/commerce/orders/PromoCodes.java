package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.PromoCodeRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Codes promo de la boutique courante, pour le commerçant : création, modification, activation et suppression.
 *
 * <p>Un code qui a servi à une commande ne se supprime pas (il se désactive) et ne change ni de nom ni de nature : les
 * commandes passées y renvoient. La devise est celle de la boutique, jamais celle de la demande.
 */
@Service
public class PromoCodes {

    /** Borne des montants : assez large pour toutes les devises, assez petite pour que les calculs ne débordent pas. */
    static final long MAX_AMOUNT = 1_000_000_000_000L;

    private final PromoCodeRepository codes;
    private final ShopCountries countries;
    private final Clock clock;

    PromoCodes(PromoCodeRepository codes, ShopCountries countries, Clock clock) {
        this.codes = codes;
        this.countries = countries;
        this.clock = clock;
    }

    /**
     * @param status ACTIVE, SCHEDULED, EXPIRED ou INACTIVE (casse libre) ; null : tous
     */
    @Transactional(readOnly = true)
    public List<PromoCodeResponse> list(String status) {
        PromoCode.Status wanted = parseStatus(status);
        Instant now = clock.instant();
        return codes.findAllByOrderByCreatedAtDescIdDesc().stream()
                .filter(code -> wanted == null || code.statusAt(now) == wanted)
                .map(code -> PromoCodeResponse.of(code, now))
                .toList();
    }

    @Transactional
    public PromoCodeResponse create(PromoCodeRequest request) {
        UUID shopId = ShopContext.require();
        Instant now = clock.instant();
        PromoCode.Terms terms = validate(request, now);
        if (codes.findByCode(terms.code()).isPresent()) {
            throw new PromoCodeRejectedException(Reason.CODE_TAKEN);
        }
        String currency = countries.of(shopId).currency().getCurrencyCode();
        boolean active = request.active() == null || request.active();
        try {
            return PromoCodeResponse.of(codes.saveAndFlush(new PromoCode(shopId, currency, terms, active)), now);
        } catch (DataIntegrityViolationException e) {
            // Deux créations simultanées du même code : la contrainte d'unicité de la base a départagé.
            throw new PromoCodeRejectedException(Reason.CODE_TAKEN);
        }
    }

    /**
     * Remplace les réglages du code.
     *
     * @param expectedVersion version lue par le commerçant ({@code If-Match}) ; refusée si le code a changé depuis
     */
    @Transactional
    public PromoCodeResponse update(UUID id, PromoCodeRequest request, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new PromoCodeRejectedException(Reason.INVALID, List.of("If-Match"));
        }
        PromoCode code = find(id);
        Instant now = clock.instant();
        PromoCode.Terms terms = validate(request, code.getStartsAt() == null ? now : code.getStartsAt());
        if (!expectedVersion.equals(code.getVersion())) {
            throw new PromoCodeRejectedException(Reason.CONFLICT);
        }
        boolean used = codes.hasBeenUsed(code.getShopId(), id);
        if (used && (!terms.code().equals(code.getCode()) || terms.kind() != code.getKind())) {
            throw new PromoCodeRejectedException(Reason.IN_USE);
        }
        if (!terms.code().equals(code.getCode())
                && codes.findByCode(terms.code()).isPresent()) {
            throw new PromoCodeRejectedException(Reason.CODE_TAKEN);
        }
        code.apply(terms, true);
        try {
            return PromoCodeResponse.of(codes.saveAndFlush(code), now);
        } catch (DataIntegrityViolationException e) {
            throw new PromoCodeRejectedException(Reason.CODE_TAKEN);
        }
    }

    /** Active ou désactive le code. Redemander l'état actuel ne change rien. */
    @Transactional
    public PromoCodeResponse setActive(UUID id, boolean active) {
        PromoCode code = find(id);
        if (code.isActive() != active) {
            code.setActive(active);
            code = codes.saveAndFlush(code);
        }
        return PromoCodeResponse.of(code, clock.instant());
    }

    /** Supprime un code qui n'a jamais servi ; sinon il se désactive. */
    @Transactional
    public void delete(UUID id) {
        PromoCode code = find(id);
        if (codes.hasBeenUsed(code.getShopId(), id)) {
            throw new PromoCodeRejectedException(Reason.IN_USE);
        }
        try {
            codes.delete(code);
            codes.flush();
        } catch (DataIntegrityViolationException e) {
            // Une commande vient d'utiliser le code : la clé étrangère protège la suppression.
            throw new PromoCodeRejectedException(Reason.IN_USE);
        }
    }

    private PromoCode find(UUID id) {
        return codes.findById(new PromoCodeKey(ShopContext.require(), id))
                .orElseThrow(() -> new PromoCodeRejectedException(Reason.NOT_FOUND));
    }

    private static PromoCode.Status parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PromoCode.Status.valueOf(status.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new PromoCodeRejectedException(Reason.INVALID, List.of("status"));
        }
    }

    /** Champs obligatoires et limites ; la devise n'est jamais lue ici. */
    private static PromoCode.Terms validate(PromoCodeRequest request, Instant defaultStart) {
        List<String> invalid = new ArrayList<>();
        String code = request.code() == null ? "" : request.code().strip().toUpperCase(Locale.ROOT);
        if (!PromoPricing.CODE.matcher(code).matches()) {
            invalid.add("code");
        }
        PromoKind kind = request.kind();
        if (kind == null) {
            invalid.add("kind");
        } else if (kind == PromoKind.PERCENT) {
            if (request.percentOff() == null || request.percentOff() < 1 || request.percentOff() > 100) {
                invalid.add("percentOff");
            }
            if (request.amountOff() != null) {
                invalid.add("amountOff");
            }
            if (request.maxDiscountAmount() != null && !amount(request.maxDiscountAmount(), 1)) {
                invalid.add("maxDiscountAmount");
            }
        } else {
            if (request.amountOff() == null || !amount(request.amountOff(), 1)) {
                invalid.add("amountOff");
            }
            if (request.percentOff() != null) {
                invalid.add("percentOff");
            }
            if (request.maxDiscountAmount() != null) {
                invalid.add("maxDiscountAmount");
            }
        }
        long min = request.minOrderAmount() == null ? 0 : request.minOrderAmount();
        if (!amount(min, 0)) {
            invalid.add("minOrderAmount");
        }
        Instant startsAt = request.startsAt() == null ? defaultStart : request.startsAt();
        if (request.endsAt() != null && !request.endsAt().isAfter(startsAt)) {
            invalid.add("endsAt");
        }
        if (request.maxUses() != null && request.maxUses() < 1) {
            invalid.add("maxUses");
        }
        if (request.maxUsesPerCustomer() != null && request.maxUsesPerCustomer() < 1) {
            invalid.add("maxUsesPerCustomer");
        }
        if (!invalid.isEmpty()) {
            throw new PromoCodeRejectedException(Reason.INVALID, invalid);
        }
        return new PromoCode.Terms(
                code,
                kind,
                request.percentOff(),
                request.amountOff(),
                request.maxDiscountAmount(),
                min,
                startsAt,
                request.endsAt(),
                request.maxUses(),
                request.maxUsesPerCustomer());
    }

    private static boolean amount(long value, long minimum) {
        return value >= minimum && value <= MAX_AMOUNT;
    }
}
