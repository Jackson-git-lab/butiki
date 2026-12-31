package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

/**
 * Une boutique. Son {@code id} est le {@code shop_id} de toutes ses données : le filtre « boutique courante »
 * porte donc ici sur {@code id}.
 *
 * <p>L'identifiant est choisi avant l'écriture ({@code Ids.next()}) : la Row-Level Security n'accepte la ligne
 * que pour la boutique courante.
 */
@Entity
@Table(name = "shops", schema = "shop")
@Filter(name = ShopFilter.NAME, condition = "id = :" + ShopFilter.PARAMETER)
public class Shop {

    @Id
    private UUID id;

    private String slug;
    private String name;

    @Enumerated(EnumType.STRING)
    private ShopCategory category;

    @Enumerated(EnumType.STRING)
    private ShopTemplate template;

    @JdbcTypeCode(SqlTypes.JSON)
    private ShopTheme theme = ShopTheme.DEFAULT;

    /** Fixé à la création : une boutique ne change pas de pays. */
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Country country;

    @Enumerated(EnumType.STRING)
    private ShopStatus status = ShopStatus.DRAFT;

    private UUID ownerAccountId;

    @JdbcTypeCode(SqlTypes.JSON)
    private SellerLegalInfo legal;

    private Instant publishedAt;

    /** Posé quand l'abonnement est impayé après la grâce ; null : boutique pas en pause. Orthogonal au statut. */
    private Instant pausedAt;

    /** Décision de la plateforme ; orthogonale au statut : lever une suspension ne change ni la publication ni la pause. */
    @Enumerated(EnumType.STRING)
    private ModerationStatus moderationStatus = ModerationStatus.ACTIVE;

    private Instant moderatedAt;
    private String moderationReason;
    private UUID moderatedBy;

    /** Fermeture demandée par le propriétaire ; null tant que la boutique est ouverte. */
    private Instant closedAt;

    /** Paiements a soldé l'argent et effacé le compte de paiement. */
    private Instant paymentsSettledAt;

    /** Dernière publication de {@code commerce.shop.closed}, répétée tant que Paiements n'a pas confirmé. */
    private Instant closureAnnouncedAt;

    /** Avis de l'effacement à venir envoyé au propriétaire. */
    private Instant purgeNotifiedAt;

    /** Identité du vendeur, médias et identité des clients effacés. */
    private Instant purgedAt;

    /** Null tant que la boutique n'est pas enregistrée : Spring Data sait ainsi qu'elle est nouvelle. */
    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private Instant updatedAt;

    protected Shop() {}

    public Shop(
            UUID id,
            String slug,
            String name,
            ShopCategory category,
            ShopTemplate template,
            Country country,
            UUID ownerAccountId) {
        this.id = Objects.requireNonNull(id, "id");
        this.slug = Objects.requireNonNull(slug, "slug");
        this.name = Objects.requireNonNull(name, "name").strip();
        this.category = Objects.requireNonNull(category, "category");
        this.template = Objects.requireNonNull(template, "template");
        this.country = Objects.requireNonNull(country, "country");
        this.ownerAccountId = Objects.requireNonNull(ownerAccountId, "ownerAccountId");
    }

    public void changeTheme(ShopTheme theme) {
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    /**
     * Nouvelle apparence choisie par le commerçant ; refusée si un champ est invalide. La révision augmente, ce
     * qui change les clés de cache de la vitrine.
     */
    public void changeAppearance(ShopTemplate template, ShopTheme requested, Predicate<String> ownMedia) {
        requireOpen();
        ShopTheme normalized = Objects.requireNonNull(requested, "theme").normalized();
        var invalid = new ArrayList<>(normalized.invalidFields());
        checkImage(invalid, "logoUrl", normalized.logoUrl(), theme == null ? null : theme.logoUrl(), ownMedia);
        checkImage(invalid, "bannerUrl", normalized.bannerUrl(), theme == null ? null : theme.bannerUrl(), ownMedia);
        if (!invalid.isEmpty()) {
            throw ShopRejectedException.invalidTheme(invalid);
        }
        if (template != null) {
            this.template = template;
        }
        int current = theme == null ? 0 : theme.currentRevision();
        this.theme = normalized.withRevision(current + 1);
    }

    /** Une adresse déjà enregistrée reste acceptée : seule une nouvelle image doit venir des médias de la boutique. */
    private static void checkImage(
            List<String> invalid, String field, String url, String current, Predicate<String> ownMedia) {
        if (url != null && !url.equals(current) && !invalid.contains(field) && !ownMedia.test(url)) {
            invalid.add(field);
        }
    }

    /** Enregistre l'identité du vendeur ; refusée si un champ obligatoire manque ou est invalide. */
    public void changeLegal(SellerLegalInfo info) {
        requireOpen();
        SellerLegalInfo normalized = Objects.requireNonNull(info, "info").normalized();
        List<String> invalid = normalized.invalidFields();
        if (!invalid.isEmpty()) {
            throw ShopRejectedException.invalidLegal(invalid);
        }
        this.legal = normalized;
    }

    /**
     * Ouvre la vitrine au public. Interdit tant que les informations légales manquent (loi n° 2013-546, art. 5), et
     * pour une boutique suspendue ou fermée. Publier une boutique déjà publiée ne change rien.
     */
    public void publish(Instant at) {
        if (status == ShopStatus.SUSPENDED || status == ShopStatus.CLOSED || isModerated()) {
            throw new ShopRejectedException(ShopRejectedException.Reason.NOT_PUBLISHABLE);
        }
        if (legal == null || !legal.invalidFields().isEmpty()) {
            throw new ShopRejectedException(ShopRejectedException.Reason.LEGAL_INCOMPLETE);
        }
        if (status != ShopStatus.PUBLISHED) {
            status = ShopStatus.PUBLISHED;
            publishedAt = at;
        }
    }

    /** Retire la vitrine du public ; la boutique redevient un brouillon. */
    public void unpublish() {
        if (status == ShopStatus.PUBLISHED) {
            status = ShopStatus.DRAFT;
        }
    }

    /** Met la boutique en pause (impayé) ; sans effet si elle l'est déjà. Le statut ne change pas. */
    public void pause(Instant at) {
        if (pausedAt == null) {
            pausedAt = Objects.requireNonNull(at, "at");
        }
    }

    /** Lève la pause. */
    public void resume() {
        pausedAt = null;
    }

    /**
     * Applique une décision de modération. Le motif (3 à 500 caractères) est obligatoire ; une action impossible depuis
     * le statut actuel est refusée. Rien n'est supprimé, ni le statut de publication ni la pause ne changent.
     */
    public void moderate(ModerationAction action, String reason, UUID actor, Instant at) {
        Objects.requireNonNull(action, "action");
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.length() < 3 || cleaned.length() > 500) {
            throw new ShopRejectedException(ShopRejectedException.Reason.INVALID_MODERATION_REASON);
        }
        if (!action.allowedFrom(moderationStatus)) {
            throw new ShopRejectedException(ShopRejectedException.Reason.MODERATION_NOT_ALLOWED);
        }
        this.moderationStatus = action.target();
        this.moderationReason = cleaned;
        this.moderatedBy = Objects.requireNonNull(actor, "actor");
        this.moderatedAt = Objects.requireNonNull(at, "at");
    }

    /**
     * Ferme la boutique : la vitrine n'est plus visible. Une boutique suspendue ou bannie peut fermer, la décision de la
     * plateforme reste.
     */
    public void close(Instant at) {
        if (status == ShopStatus.CLOSED) {
            throw new IllegalStateException("Boutique déjà fermée : " + id);
        }
        status = ShopStatus.CLOSED;
        closedAt = Objects.requireNonNull(at, "at");
        closureAnnouncedAt = at;
        paymentsSettledAt = null;
        purgeNotifiedAt = null;
    }

    /** Rouvre en brouillon : le propriétaire republie lui-même. Impossible une fois les données effacées. */
    public void reopen() {
        if (status != ShopStatus.CLOSED || purgedAt != null) {
            throw new ShopRejectedException(ShopRejectedException.Reason.NOT_REOPENABLE);
        }
        status = ShopStatus.DRAFT;
        closedAt = null;
        closureAnnouncedAt = null;
        paymentsSettledAt = null;
        purgeNotifiedAt = null;
    }

    public void announceClosure(Instant at) {
        closureAnnouncedAt = at;
    }

    public void markPurgeNotified(Instant at) {
        purgeNotifiedAt = at;
    }

    /** Efface l'identité du vendeur et l'apparence (logo, bannière, pages À propos et Contact). */
    public void purge(Instant at) {
        if (status != ShopStatus.CLOSED) {
            throw new IllegalStateException("Seule une boutique fermée s'efface : " + id);
        }
        legal = null;
        theme = ShopTheme.DEFAULT;
        purgedAt = Objects.requireNonNull(at, "at");
    }

    public Optional<Instant> getClosedAt() {
        return Optional.ofNullable(closedAt);
    }

    public Optional<Instant> getPaymentsSettledAt() {
        return Optional.ofNullable(paymentsSettledAt);
    }

    public Optional<Instant> getClosureAnnouncedAt() {
        return Optional.ofNullable(closureAnnouncedAt);
    }

    public Optional<Instant> getPurgeNotifiedAt() {
        return Optional.ofNullable(purgeNotifiedAt);
    }

    public Optional<Instant> getPurgedAt() {
        return Optional.ofNullable(purgedAt);
    }

    private void requireOpen() {
        if (status == ShopStatus.CLOSED) {
            throw new ShopRejectedException(ShopRejectedException.Reason.CLOSED);
        }
    }

    public boolean isModerated() {
        return moderationStatus != ModerationStatus.ACTIVE;
    }

    public boolean isPaused() {
        return pausedAt != null;
    }

    public Optional<SellerLegalInfo> getLegal() {
        return Optional.ofNullable(legal);
    }

    public Optional<Instant> getPublishedAt() {
        return Optional.ofNullable(publishedAt);
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }

    public ShopCategory getCategory() {
        return category;
    }

    public ShopTemplate getTemplate() {
        return template;
    }

    public Country getCountry() {
        return country;
    }

    public ShopTheme getTheme() {
        return theme;
    }

    public ShopStatus getStatus() {
        return status;
    }

    public ModerationStatus getModerationStatus() {
        return moderationStatus;
    }

    public Optional<Instant> getModeratedAt() {
        return Optional.ofNullable(moderatedAt);
    }

    public Optional<String> getModerationReason() {
        return Optional.ofNullable(moderationReason);
    }

    public Optional<UUID> getModeratedBy() {
        return Optional.ofNullable(moderatedBy);
    }

    public UUID getOwnerAccountId() {
        return ownerAccountId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
