package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.InvoiceDocument.Buyer;
import ci.butiki.commerce.subscriptions.InvoiceDocument.Line;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.PreDestroy;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Factures d'abonnement. Émise dans la transaction qui règle l'échéance : numéro, ligne en ajout seul et événement
 * sont validés ensemble ou pas du tout. Le PDF s'écrit ensuite dans le compartiment privé ; s'il échoue, la tâche de
 * rattrapage le refait à partir de l'instantané en base.
 */
@Service
class Invoices {

    static final String INVOICE_ISSUED = "commerce.subscription.invoice-issued";
    static final String PREFIX = "BTK";
    private static final Logger LOG = LoggerFactory.getLogger(Invoices.class);
    private static final String PAYMENT_FEES = "Frais du prestataire de paiement";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH);

    /** Facture telle qu'elle se liste. */
    @Schema(name = "InvoiceSummary")
    record Summary(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String number,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant issuedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant periodStart,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant periodEnd,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String currency,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean pdfAvailable) {}

    record Download(String fileName, byte[] content) {}

    private record Stored(String number, String pdfKey) {}

    private final JdbcTemplate jdbc;
    private final InvoiceStorage storage;
    private final InvoiceProperties properties;
    private final SubscriptionOutbox outbox;
    private final ShopDirectory shops;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final InvoicePdf pdf = new InvoicePdf();
    /** Écriture des PDF juste après la validation : deux fils au plus, file bornée ; le reste va au rattrapage. */
    private final ThreadPoolExecutor pdfWriter =
            new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(100), runnable -> {
                Thread thread = new Thread(runnable, "invoice-pdf");
                thread.setDaemon(true);
                return thread;
            });

    /** L'indicateur placeholderAllowed du vendeur est hors de l'instantané : absent à la relecture, donc faux. */
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    Invoices(
            JdbcTemplate jdbc,
            InvoiceStorage storage,
            InvoiceProperties properties,
            SubscriptionOutbox outbox,
            ShopDirectory shops,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.properties = properties;
        this.outbox = outbox;
        this.shops = shops;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.pdfWriter.allowCoreThreadTimeOut(true);
    }

    @PreDestroy
    void stop() {
        pdfWriter.shutdown();
    }

    /**
     * Émet la facture d'un règlement. À appeler dans la transaction et la boutique du règlement. Rend le numéro
     * attribué ; rend vide si rien n'est à facturer (montant nul) ou si la facture existe déjà (échéance, ou paiement
     * rejoué).
     *
     * @param paymentId paiement en ligne qui règle l'échéance ; {@code null} pour une période enregistrée hors ligne
     * @param credit période payée d'avance (double paiement) : facturée à part, sans période propre
     * @param periodStart début de la période ; {@code null} si {@code credit}
     * @param merchantAmount prix de l'offre ; les frais de paiement, éventuels, forment une ligne à part
     */
    Optional<String> issue(
            UUID shopId,
            Country country,
            UUID chargeId,
            UUID paymentId,
            boolean credit,
            String planName,
            Instant periodStart,
            Instant periodEnd,
            long merchantAmount,
            long feeAmount,
            String currency) {
        long total = merchantAmount + feeAmount;
        if (total == 0 || exists(shopId, chargeId, paymentId, credit)) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        UUID id = Ids.next();
        ShopProfile profile = shops.profileOf(shopId).orElse(null);
        Buyer buyer = new Buyer(
                profile == null ? "Boutique" : profile.name(),
                country.code(),
                profile == null ? null : profile.contactPhone(),
                profile == null ? null : profile.contactEmail());
        List<Line> lines = new ArrayList<>();
        String label = credit
                ? "Abonnement " + planName + ", une période payée d'avance"
                : label(planName, periodStart, periodEnd, country);
        lines.add(new Line(label, merchantAmount));
        if (feeAmount > 0) {
            lines.add(new Line(PAYMENT_FEES, feeAmount));
        }
        // Le numéro se prend le plus tard possible : la ligne du compteur reste verrouillée jusqu'à la validation.
        String number = nextNumber(now);
        jdbc.update(
                """
                insert into subscriptions.invoices
                    (shop_id, id, number, charge_id, payment_id, credit, issued_at, period_start, period_end, seller,
                     buyer, lines, total_amount, currency)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?)
                """,
                shopId,
                id,
                number,
                chargeId,
                paymentId,
                credit,
                Timestamp.from(now),
                periodStart == null ? null : Timestamp.from(periodStart),
                periodEnd == null ? null : Timestamp.from(periodEnd),
                json.writeValueAsString(properties.seller()),
                json.writeValueAsString(buyer),
                json.writeValueAsString(lines),
                total,
                currency);
        jdbc.update("insert into subscriptions.invoice_pdf_backlog (shop_id, invoice_id) values (?, ?)", shopId, id);
        outbox.publish(shopId, INVOICE_ISSUED, event(id, number, total, currency, periodStart, periodEnd, buyer), now);
        storeAfterCommit(shopId, id);
        return Optional.of(number);
    }

    private Map<String, Object> event(
            UUID id, String number, long total, String currency, Instant start, Instant end, Buyer buyer) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("invoiceId", id.toString());
        data.put("number", number);
        data.put("totalAmount", total);
        data.put("currency", currency);
        if (start != null && end != null) {
            data.put("periodStart", start.toString());
            data.put("periodEnd", end.toString());
        }
        data.put("country", buyer.country());
        data.put("shopName", buyer.name());
        if (buyer.phone() != null || buyer.email() != null) {
            Map<String, Object> merchant = new LinkedHashMap<>();
            if (buyer.phone() != null) {
                merchant.put("phone", buyer.phone());
            }
            if (buyer.email() != null) {
                merchant.put("email", buyer.email());
            }
            data.put("merchant", merchant);
        }
        return data;
    }

    /** « Abonnement Essentiel, 3 déc. – 2 janv. » : la dernière journée de la période, dans le fuseau du pays. */
    static String label(String planName, Instant start, Instant end, Country country) {
        var zone = country.timeZone();
        return "Abonnement " + planName + ", " + DAY.format(start.atZone(zone)) + " – "
                + DAY.format(end.minus(java.time.Duration.ofDays(1)).atZone(zone));
    }

    /** Une facture par échéance (hors crédit) et par paiement : un règlement rejoué ne refacture pas. */
    private boolean exists(UUID shopId, UUID chargeId, UUID paymentId, boolean credit) {
        Boolean found = jdbc.queryForObject("""
                select exists (select 1 from subscriptions.invoices
                               where shop_id = ? and ((not ? and charge_id = ? and not credit)
                                                      or (?::uuid is not null and payment_id = ?::uuid)))
                """, Boolean.class, shopId, credit, chargeId, paymentId, paymentId);
        return Boolean.TRUE.equals(found);
    }

    /**
     * Numéro suivant, pris dans la transaction de l'émission : la ligne du compteur reste verrouillée jusqu'à la
     * validation, donc deux émissions se suivent et une émission annulée rend son numéro. L'année est celle de
     * l'émission en UTC.
     */
    String nextNumber(Instant at) {
        int year = at.atOffset(ZoneOffset.UTC).getYear();
        Long value = jdbc.queryForObject("""
                insert into subscriptions.invoice_counters (prefix, year, next_value) values (?, ?, 2)
                on conflict (prefix, year) do update set next_value = invoice_counters.next_value + 1
                returning next_value - 1
                """, Long.class, PREFIX, year);
        return String.format(Locale.ROOT, "%s-%d-%06d", PREFIX, year, value);
    }

    /** Une fois la transaction validée, essaie d'écrire le PDF sans bloquer le règlement. */
    private void storeAfterCommit(UUID shopId, UUID invoiceId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    pdfWriter.execute(() -> {
                        try {
                            storePdf(shopId, invoiceId);
                        } catch (RuntimeException e) {
                            LOG.warn(
                                    "PDF de la facture {} non rangé, la tâche de rattrapage reprendra : {}",
                                    invoiceId,
                                    e.toString());
                        }
                    });
                } catch (RejectedExecutionException e) {
                    LOG.warn(
                            "File d'écriture des PDF pleine : la facture {} sera reprise par le rattrapage", invoiceId);
                }
            }
        });
    }

    /**
     * Range le PDF d'une facture qui n'en a pas encore, puis pose une fois pour toutes sa clé, son empreinte et sa
     * taille. La ligne est verrouillée pendant l'opération : deux instances ne rangent pas deux PDF différents.
     *
     * @return vrai si ce passage a rangé le PDF
     */
    boolean storePdf(UUID shopId, UUID invoiceId) {
        Boolean stored = ShopContext.run(
                shopId,
                () -> tx.execute(status -> {
                    var rows = jdbc.query(
                            """
                    select number, issued_at, period_start, period_end, currency, total_amount, seller::text as seller,
                           buyer::text as buyer, lines::text as lines
                    from subscriptions.invoices
                    where shop_id = ? and id = ? and pdf_key is null
                    for update
                    """,
                            (rs, row) -> new InvoiceDocument(
                                    rs.getString("number"),
                                    rs.getTimestamp("issued_at").toInstant(),
                                    rs.getTimestamp("period_start").toInstant(),
                                    rs.getTimestamp("period_end").toInstant(),
                                    rs.getString("currency"),
                                    rs.getLong("total_amount"),
                                    json.readValue(rs.getString("seller"), InvoiceProperties.Seller.class),
                                    json.readValue(rs.getString("buyer"), Buyer.class),
                                    json.readValue(rs.getString("lines"), new TypeReference<List<Line>>() {})),
                            shopId,
                            invoiceId);
                    if (rows.isEmpty()) {
                        jdbc.update("delete from subscriptions.invoice_pdf_backlog where invoice_id = ?", invoiceId);
                        return false;
                    }
                    InvoiceDocument invoice = rows.getFirst();
                    byte[] content = pdf.render(invoice);
                    String key = objectKey(invoice);
                    storage.write(key, content);
                    jdbc.update(
                            "update subscriptions.invoices set pdf_key = ?, pdf_sha256 = ?, pdf_size = ?"
                                    + " where shop_id = ? and id = ? and pdf_key is null",
                            key,
                            sha256(content),
                            (long) content.length,
                            shopId,
                            invoiceId);
                    jdbc.update("delete from subscriptions.invoice_pdf_backlog where invoice_id = ?", invoiceId);
                    return true;
                }));
        return Boolean.TRUE.equals(stored);
    }

    /** {@code invoices/<année>/<numéro>.pdf}. */
    static String objectKey(InvoiceDocument invoice) {
        String[] parts = invoice.number().split("-");
        return "invoices/" + parts[1] + "/" + invoice.number() + ".pdf";
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /**
     * Rattrapage : reprend les factures sans PDF depuis au moins {@code catchUpMinAge}. Chaque facture est réservée
     * ({@code FOR UPDATE SKIP LOCKED}) en repoussant sa prochaine reprise : deux instances ne prennent pas la même, et
     * une facture qui échoue est reprise de moins en moins souvent (5 min par essai, 1 h au plus).
     *
     * @return le nombre de PDF rangés
     */
    int catchUp(int batch) {
        Instant now = clock.instant();
        var pending = tx.execute(status -> jdbc.query(
                """
                update subscriptions.invoice_pdf_backlog b
                set attempts = b.attempts + 1,
                    next_attempt_at = ?::timestamptz + least(b.attempts + 1, 12) * interval '5 minutes'
                where b.invoice_id in (
                    select invoice_id from subscriptions.invoice_pdf_backlog
                    where created_at <= ? and next_attempt_at <= ?
                    order by created_at limit ?
                    for update skip locked)
                returning b.shop_id, b.invoice_id, b.attempts
                """,
                (rs, row) -> new Claimed(rs.getObject("shop_id", UUID.class), rs.getObject("invoice_id", UUID.class)),
                Timestamp.from(now),
                Timestamp.from(now.minus(properties.catchUpMinAge())),
                Timestamp.from(now),
                batch));
        int stored = 0;
        for (Claimed claimed : pending == null ? List.<Claimed>of() : pending) {
            try {
                if (storePdf(claimed.shopId(), claimed.invoiceId())) {
                    stored++;
                }
            } catch (RuntimeException e) {
                LOG.warn("PDF de la facture {} toujours impossible : {}", claimed.invoiceId(), e.toString());
            }
        }
        long stuck = stuckForMoreThanAnHour(now);
        if (stuck > 0) {
            LOG.warn("{} facture(s) sans PDF depuis plus d'1 h : vérifier Garage et la clé du compartiment", stuck);
        }
        return stored;
    }

    private record Claimed(UUID shopId, UUID invoiceId) {}

    /** Factures sans PDF depuis plus d'1 h : à surveiller (alerte sur ce journal ou jauge). */
    long stuckForMoreThanAnHour(Instant now) {
        Long count = jdbc.queryForObject(
                "select count(*) from subscriptions.invoice_pdf_backlog where created_at <= ?",
                Long.class,
                Timestamp.from(now.minus(java.time.Duration.ofHours(1))));
        return count == null ? 0 : count;
    }

    /** Factures de la boutique courante, les plus récentes d'abord. À lire dans une transaction (Row-Level Security). */
    List<Summary> list(UUID shopId) {
        return jdbc.query(
                """
                select id, number, issued_at, period_start, period_end, total_amount, currency, pdf_key is not null as ready
                from subscriptions.invoices where shop_id = ? order by issued_at desc, number desc
                """,
                (rs, row) -> new Summary(
                        rs.getObject("id", UUID.class),
                        rs.getString("number"),
                        rs.getTimestamp("issued_at").toInstant(),
                        instant(rs.getTimestamp("period_start")),
                        instant(rs.getTimestamp("period_end")),
                        rs.getLong("total_amount"),
                        rs.getString("currency"),
                        rs.getBoolean("ready")),
                shopId);
    }

    private static Instant instant(Timestamp stamp) {
        return stamp == null ? null : stamp.toInstant();
    }

    /**
     * PDF d'une facture de la boutique courante. À appeler hors transaction : la connexion à la base est rendue avant
     * la lecture du stockage.
     */
    Download download(UUID shopId, UUID invoiceId) {
        Stored invoice = tx.execute(status -> stored(shopId, invoiceId));
        return new Download(invoice.number() + ".pdf", storage.read(invoice.pdfKey()));
    }

    private Stored stored(UUID shopId, UUID invoiceId) {
        var rows = jdbc.query(
                "select number, pdf_key from subscriptions.invoices where shop_id = ? and id = ?",
                (rs, row) -> new Stored(rs.getString("number"), rs.getString("pdf_key")),
                shopId,
                invoiceId);
        if (rows.isEmpty()) {
            throw new SubscriptionRejectedException(Reason.INVOICE_NOT_FOUND);
        }
        Stored invoice = rows.getFirst();
        if (invoice.pdfKey() == null) {
            throw new SubscriptionRejectedException(Reason.INVOICE_PENDING);
        }
        return invoice;
    }
}
