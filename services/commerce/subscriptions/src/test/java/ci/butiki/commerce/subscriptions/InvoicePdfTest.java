package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.subscriptions.InvoiceDocument.Buyer;
import ci.butiki.commerce.subscriptions.InvoiceDocument.Line;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class InvoicePdfTest {

    private static final InvoiceProperties.Seller SELLER = new InvoiceProperties.Seller(
            "Butiki SARL", "Abidjan, Plateau", "CI-ABJ-2026-B-00000", "0000000A", "TVA non applicable", false);

    private InvoiceDocument invoice() {
        return new InvoiceDocument(
                "BTK-2026-000142",
                Instant.parse("2026-12-03T09:30:00Z"),
                Instant.parse("2026-12-03T09:30:00Z"),
                Instant.parse("2027-01-03T09:30:00Z"),
                "XOF",
                5153,
                SELLER,
                new Buyer("Chez Aïcha, épicerie", "CI", "+2250712345678", "aicha@example.com"),
                List.of(
                        new Line("Abonnement Essentiel, 3 déc. – 2 janv.", 5000),
                        new Line("Frais du prestataire de paiement", 153)));
    }

    @Test
    void thePdfEmbedsTheFontAndKeepsTheAccents() throws Exception {
        byte[] pdf = new InvoicePdf().render(invoice());

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(new String(pdf, StandardCharsets.ISO_8859_1)).contains("/FontFile2");
        PdfReader reader = new PdfReader(pdf);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        assertThat(text)
                .contains("BTK-2026-000142")
                .contains("Chez Aïcha, épicerie")
                .contains("Frais du prestataire de paiement")
                .contains("Période")
                .contains("Émise le 3 décembre 2026");
        assertThat(text.replaceAll("[\\s\u00a0]+", " "))
                .contains("5 153 FCFA")
                .contains("153 FCFA")
                .contains("au 2 janvier 2027");
    }

    @Test
    void amountsFollowTheCurrencyDecimals() {
        assertThat(InvoicePdf.money(5000, "XOF")).isEqualTo("5\u00a0000\u00a0FCFA");
        assertThat(InvoicePdf.money(1250, "UGX")).isEqualTo("1\u00a0250\u00a0UGX");
        assertThat(InvoicePdf.money(1999, "EUR")).isEqualTo("19,99\u00a0EUR");
    }

    @Test
    void aPrepaidPeriodInvoiceHasNoPeriodLine() throws Exception {
        var base = invoice();
        var credit = new InvoiceDocument(
                base.number(),
                base.issuedAt(),
                null,
                null,
                "XOF",
                5000,
                base.seller(),
                base.buyer(),
                List.of(new Line("Abonnement Essentiel, une période payée d'avance", 5000)));

        String text = new PdfTextExtractor(new PdfReader(new InvoicePdf().render(credit))).getTextFromPage(1);

        assertThat(text).contains("une période payée d'avance").doesNotContain("Période :");
    }
}
