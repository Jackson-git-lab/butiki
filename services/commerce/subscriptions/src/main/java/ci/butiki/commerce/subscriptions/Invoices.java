package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.InvoiceDocument.Buyer;
import ci.butiki.commerce.subscriptions.InvoiceDocument.Line;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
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
    record Summary(
            UUID id,
            String number,
            Instant issuedAt,
            Instant periodStart,
            Instant periodEnd,
            long totalAmount,
            String currency,
            boolean pdfAvailable) {}

    private record Stored(String number, String pdfKey) {}

    private final JdbcTemplate jdbc;
    private final InvoiceStorage storage;
    private final InvoiceProperties properties;
    private final SubscriptionOutbox outbox;
    private final ShopDirectory shops;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final InvoicePdf pdf = new InvoicePdf();
    private final JsonMapper json = JsonMapper.builder().build();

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
    }

    /**
     * Émet la facture d'une échéance réglée. À appeler dans la transaction et la boutique du règlement. Rend le
     * numéro attribué ; une échéance déjà facturée ne l'est pas deux fois (rend vide).
     *
     * @param merchantAmount prix de l'offre ; les frais de paiement, éventuels, forment une ligne à part
     */
    Optional<String> issue(
            UUID shopId,
            Country country,
            UUID chargeId,
            String planName,
            Instant periodStart,
            Instant periodEnd,
            long merchantAmount,
            long feeAmount,
            String currency) {
        if (exists(shopId, chargeId)) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        UUID id = Ids.next();
        String number = nextNumber(now);
        ShopProfile profile = shops.profileOf(shopId).orElse(null);
        Buyer buyer = new Buyer(
                profile == null ? "Boutique" : profile.name(),
                country.code(),
                profile == null ? null : profile.contactPhone(),
                profile == null ? null : profile.contactEmail());
        List<Line> lines = new java.util.ArrayList<>();
        lines.add(new Line(label(planName, periodStart, periodEnd, country), merchantAmount));
        if (feeAmount > 0) {
            lines.add(new Line(PAYMENT_FEES, feeAmount));
        }
        long total = merchantAmount + feeAmount;
        jdbc.update(
                """
                insert into subscriptions.invoices
                    (shop_id, id, number, charge_id, issued_at, period_start, period_end, seller, buyer, lines,
                     total_amount, currency)
                values (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?)
                """,
                shopId,
                id,
                number,
                chargeId,
                Timestamp.from(now),
                Timestamp.from(periodStart),
                Timestamp.from(periodEnd),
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
        data.put("periodStart", start.toString());
        data.put("periodEnd", end.toString());
        data.put("country", buyer.country());
        data.put("shopName", buyer.name());
        if (buyer.phone() != null) {
            Map<String, Object> merchant = new LinkedHashMap<>();
            merchant.put("phone", buyer.phone());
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

    private boolean exists(UUID shopId, UUID chargeId) {
        Boolean found = jdbc.queryForObject(
                "select exists (select 1 from subscriptions.invoices where shop_id = ? and charge_id = ?)",
                Boolean.class,
                shopId,
                chargeId);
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
                CompletableFuture.runAsync(() -> {
                    try {
                        storePdf(shopId, invoiceId);
                    } catch (RuntimeException e) {
                        LOG.warn(
                                "PDF de la facture {} non rangé, la tâche de rattrapage reprendra : {}",
                                invoiceId,
                                e.toString());
                    }
                });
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
     * Rattrapage : reprend les factures sans PDF depuis au moins {@code catchUpMinAge}.
     *
     * @return le nombre de PDF rangés
     */
    int catchUp(int batch) {
        Instant cutoff = clock.instant().minus(properties.catchUpMinAge());
        var pending = jdbc.query(
                """
                select shop_id, invoice_id from subscriptions.invoice_pdf_backlog
                where created_at <= ? order by created_at limit ?
                """,
                (rs, row) -> Map.entry(rs.getObject("shop_id", UUID.class), rs.getObject("invoice_id", UUID.class)),
                Timestamp.from(cutoff),
                batch);
        int stored = 0;
        for (var entry : pending) {
            try {
                if (storePdf(entry.getKey(), entry.getValue())) {
                    stored++;
                }
            } catch (RuntimeException e) {
                LOG.warn("PDF de la facture {} toujours impossible : {}", entry.getValue(), e.toString());
            }
        }
        return stored;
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
                        rs.getTimestamp("period_start").toInstant(),
                        rs.getTimestamp("period_end").toInstant(),
                        rs.getLong("total_amount"),
                        rs.getString("currency"),
                        rs.getBoolean("ready")),
                shopId);
    }

    /** URL signée de téléchargement. À appeler dans une transaction de la boutique. */
    URI downloadUrl(UUID shopId, UUID invoiceId) {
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
        return storage.presignDownload(invoice.pdfKey(), invoice.number() + ".pdf", properties.downloadUrlTtl());
    }
}
