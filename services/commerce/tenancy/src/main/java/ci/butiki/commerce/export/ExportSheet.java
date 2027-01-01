package ci.butiki.commerce.export;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Un tableau exporté, dans la langue demandée : en français, colonnes séparées par des points-virgules et décimales
 * à virgule, comme l'attend un tableur réglé en français ; en anglais, virgules et point. Les montants sont donnés en
 * unités de la devise, les dates à l'heure de la boutique.
 */
public final class ExportSheet {

    /** Au-delà, l'export est refusé plutôt que tronqué : un fichier comptable incomplet tromperait. */
    public static final int MAX_ROWS = 20_000;

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final boolean english;
    private final ZoneId zone;
    private final int decimals;
    private final CsvWriter writer;

    /**
     * @param language {@code en} pour l'anglais, sinon le français
     * @param zone fuseau de la boutique
     * @param decimals décimales de la devise de la boutique (les montants sont stockés en unités mineures)
     */
    public ExportSheet(String language, ZoneId zone, int decimals) {
        this.english = "en".equalsIgnoreCase(language);
        this.zone = zone;
        this.decimals = decimals;
        this.writer = new CsvWriter(english ? ',' : ';');
    }

    /** Le libellé dans la langue du fichier. */
    public String text(String french, String inEnglish) {
        return english ? inEnglish : french;
    }

    public String amount(long minorUnits) {
        String plain = BigDecimal.valueOf(minorUnits, decimals).toPlainString();
        return english ? plain : plain.replace('.', ',');
    }

    public String day(Instant at) {
        return DAY.format(at.atZone(zone));
    }

    public String dayTime(Instant at) {
        return DAY_TIME.format(at.atZone(zone));
    }

    public ExportSheet row(List<String> cells) {
        writer.row(cells);
        return this;
    }

    public byte[] bytes() {
        return writer.bytes();
    }

    /** Le fichier en pièce jointe, {@code <nom>-<début>_<fin>.csv}, sans mise en cache. */
    public ResponseEntity<byte[]> attachment(String name, ExportPeriod period) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(name + "-" + period.from() + "_" + period.to() + ".csv")
                                .build()
                                .toString())
                .contentType(CSV)
                .body(bytes());
    }
}
