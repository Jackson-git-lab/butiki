package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.InvoiceDocument.Line;
import ci.butiki.commerce.tenancy.Country;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.Locale;
import java.util.Set;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/** Dessine la facture en PDF, en mémoire, avec une police embarquée (les accents du français restent lisibles). */
final class InvoicePdf {

    private static final Set<String> FRANC_CFA = Set.of("XOF", "XAF");
    private static final float MARGIN = 48;

    private final byte[] regular;
    private final byte[] bold;

    InvoicePdf() {
        this.regular = font("/fonts/DejaVuSans.ttf");
        this.bold = font("/fonts/DejaVuSans-Bold.ttf");
    }

    byte[] render(InvoiceDocument invoice) {
        var zone = Country.valueOf(invoice.buyer().country()).timeZone();
        var date = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.FRENCH).withZone(zone);
        var out = new ByteArrayOutputStream();
        var document = new Document(PageSize.A4, MARGIN, MARGIN, MARGIN, MARGIN);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle("Facture " + invoice.number());
            document.addAuthor(invoice.seller().legalName());
            document.open();
            BaseFont regularBase =
                    BaseFont.createFont("DejaVuSans.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, regular, null);
            BaseFont boldBase = BaseFont.createFont(
                    "DejaVuSans-Bold.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bold, null);
            Font body = new Font(regularBase, 10);
            Font small = new Font(regularBase, 8);
            Font strong = new Font(boldBase, 10);
            Font title = new Font(boldBase, 20);

            document.add(new Paragraph("Facture", title));
            document.add(new Paragraph("N° " + invoice.number(), strong));
            document.add(new Paragraph("Émise le " + date.format(invoice.issuedAt()), body));
            if (invoice.periodStart() != null && invoice.periodEnd() != null) {
                document.add(new Paragraph(
                        "Période : " + date.format(invoice.periodStart()) + " au "
                                + date.format(invoice.periodEnd().minus(java.time.Duration.ofDays(1))),
                        body));
            }
            document.add(new Paragraph(" "));

            var parties = new PdfPTable(2);
            parties.setWidthPercentage(100);
            parties.addCell(party(
                    "Vendeur",
                    strong,
                    body,
                    invoice.seller().legalName(),
                    invoice.seller().address(),
                    "RCCM : " + invoice.seller().rccm(),
                    "NCC : " + invoice.seller().ncc()));
            parties.addCell(party(
                    "Client",
                    strong,
                    body,
                    invoice.buyer().name(),
                    invoice.buyer().email(),
                    invoice.buyer().phone()));
            document.add(parties);
            document.add(new Paragraph(" "));

            var lines = new PdfPTable(new float[] {4, 1.4f});
            lines.setWidthPercentage(100);
            lines.addCell(header("Désignation", strong, Element.ALIGN_LEFT));
            lines.addCell(header("Montant", strong, Element.ALIGN_RIGHT));
            for (Line line : invoice.lines()) {
                lines.addCell(cell(line.label(), body, Element.ALIGN_LEFT, Rectangle.BOTTOM));
                lines.addCell(
                        cell(money(line.amount(), invoice.currency()), body, Element.ALIGN_RIGHT, Rectangle.BOTTOM));
            }
            lines.addCell(cell("Total à payer", strong, Element.ALIGN_LEFT, Rectangle.NO_BORDER));
            lines.addCell(
                    cell(money(invoice.total(), invoice.currency()), strong, Element.ALIGN_RIGHT, Rectangle.NO_BORDER));
            document.add(lines);
            document.add(new Paragraph(" "));
            document.add(new Paragraph(invoice.seller().vatNote(), small));
            document.add(new Paragraph("Facture conservée 10 ans.", small));
            document.close();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Facture " + invoice.number() + " : PDF impossible", e);
        }
        return out.toByteArray();
    }

    /** « 5 153 FCFA » : espaces insécables entre les milliers, centimes seulement pour les devises qui en ont. */
    static String money(long amount, String currency) {
        Currency c = Currency.getInstance(currency);
        int digits = Math.max(c.getDefaultFractionDigits(), 0);
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(digits);
        format.setMaximumFractionDigits(digits);
        String number = format.format(amount / Math.pow(10, digits))
                .replace('\u202f', '\u00a0')
                .replace(' ', '\u00a0');
        return number + "\u00a0" + (FRANC_CFA.contains(currency) ? "FCFA" : currency);
    }

    private static PdfPCell party(String heading, Font strong, Font body, String... rows) {
        var cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.addElement(new Paragraph(heading, strong));
        for (String row : rows) {
            if (row != null && !row.isBlank()) {
                cell.addElement(new Paragraph(row, body));
            }
        }
        return cell;
    }

    private static PdfPCell header(String text, Font font, int align) {
        var cell = cell(text, font, align, Rectangle.BOTTOM);
        cell.setBorderWidth(1.2f);
        return cell;
    }

    private static PdfPCell cell(String text, Font font, int align, int border) {
        var cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setBorder(border);
        cell.setPadding(5);
        return cell;
    }

    private static byte[] font(String resource) {
        try (InputStream in = InvoicePdf.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Police introuvable : " + resource);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
