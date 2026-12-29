package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.ProductOffers;
import ci.butiki.commerce.catalog.ProductOffers.Offer;
import ci.butiki.commerce.orders.PricedCart.LineStatus;
import ci.butiki.commerce.orders.PricedCart.PricedLine;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Panier d'invité : gardé tel que le client l'a composé (sans les produits inconnus de la boutique), puis recalculé
 * à chaque lecture avec les prix et le stock du moment. Rien n'est réservé ici : le stock l'est à la création de la commande.
 */
@Service
public class Carts {

    static final int MAX_LINES = 50;
    static final int MAX_QUANTITY = 99;

    private final CartStore store;
    private final ProductOffers offers;

    private final ShopCountries countries;
    private final CartCreationLimiter limiter;

    Carts(CartStore store, ProductOffers offers, ShopCountries countries, CartCreationLimiter limiter) {
        this.limiter = limiter;
        this.store = store;
        this.offers = offers;
        this.countries = countries;
    }

    /** À appeler dans le contexte de la boutique ({@code ShopContext}). */
    public PricedCart get(UUID shopId, UUID cartId) {
        return price(shopId, cartId, store.load(shopId, cartId));
    }

    /**
     * Remplace le panier ; les lignes en double sont regroupées, les quantités nulles retirées. Les produits
     * inconnus sont rendus indisponibles dans la réponse mais pas enregistrés. {@code ip} : adresse du visiteur,
     * dont les nouveaux paniers sont limités (429 {@code cart.too-many}).
     */
    public PricedCart replace(UUID shopId, UUID cartId, CartRequest request, String ip) {
        List<CartLine> lines = normalize(request == null ? null : request.lines());
        Set<UUID> known =
                offers.existing(lines.stream().map(CartLine::productId).toList());
        List<CartLine> kept =
                lines.stream().filter(l -> known.contains(l.productId())).toList();
        if (!kept.isEmpty() && !store.exists(shopId, cartId)) {
            limiter.acquire(ip).ifPresent(wait -> {
                throw CartCreationLimiter.tooMany(wait);
            });
        }
        store.save(shopId, cartId, kept);
        return price(shopId, cartId, lines);
    }

    static List<CartLine> normalize(List<CartLine> lines) {
        var merged = new LinkedHashMap<List<UUID>, CartLine>();
        for (CartLine line : lines == null ? List.<CartLine>of() : lines) {
            if (line == null || line.productId() == null || line.quantity() <= 0) {
                continue;
            }
            var key = java.util.Arrays.asList(line.productId(), line.variantId());
            merged.merge(
                    key,
                    line,
                    (a, b) -> new CartLine(
                            a.productId(), a.variantId(), a.quantity() + b.quantity(), b.seenPriceAmount()));
        }
        if (merged.size() > MAX_LINES) {
            throw new InvalidCartException();
        }
        return merged.values().stream()
                .map(l -> new CartLine(
                        l.productId(), l.variantId(), Math.min(l.quantity(), MAX_QUANTITY), l.seenPriceAmount()))
                .toList();
    }

    PricedCart price(UUID shopId, UUID cartId, List<CartLine> lines) {
        Map<UUID, Offer> current =
                offers.offers(lines.stream().map(CartLine::productId).toList());
        var priced = new ArrayList<PricedLine>();
        long total = 0;
        int items = 0;
        // Devise de la boutique, y compris pour un panier vide.
        String currency = countries.of(shopId).currency().getCurrencyCode();
        for (CartLine line : lines) {
            Offer offer = current.get(line.productId());
            var variant = offer == null || line.variantId() == null ? null : offer.variant(line.variantId());
            boolean gone = offer == null
                    || (line.variantId() == null ? !offer.variants().isEmpty() : variant.isEmpty());
            if (gone) {
                priced.add(new PricedLine(
                        line.productId(),
                        line.variantId(),
                        offer == null ? null : offer.name(),
                        null,
                        offer == null ? null : offer.imageUrl(),
                        0,
                        line.quantity(),
                        0,
                        LineStatus.UNAVAILABLE,
                        null,
                        null));
                continue;
            }
            long unit = variant == null ? offer.priceAmount() : variant.get().priceAmount();
            int stock = variant == null ? offer.stockQuantity() : variant.get().stockQuantity();
            LineStatus status = LineStatus.OK;
            if (stock < line.quantity()) {
                status = LineStatus.INSUFFICIENT_STOCK;
            } else if (line.seenPriceAmount() != null && !Objects.equals(line.seenPriceAmount(), unit)) {
                status = LineStatus.PRICE_CHANGED;
            }
            total += unit * line.quantity();
            items += line.quantity();
            priced.add(new PricedLine(
                    line.productId(),
                    line.variantId(),
                    offer.name(),
                    variant == null ? null : variant.get().label(),
                    offer.imageUrl(),
                    unit,
                    line.quantity(),
                    unit * line.quantity(),
                    status,
                    status == LineStatus.INSUFFICIENT_STOCK ? Math.max(stock, 0) : null,
                    status == LineStatus.PRICE_CHANGED ? line.seenPriceAmount() : null));
        }
        boolean ready = !priced.isEmpty() && priced.stream().allMatch(l -> l.status() == LineStatus.OK);
        return new PricedCart(cartId, priced, total, currency, items, ready);
    }

    /** Trop de lignes différentes : un vrai client n'en a pas besoin, on protège Valkey. */
    static class InvalidCartException extends RuntimeException {
        InvalidCartException() {
            super("cart.invalid");
        }
    }
}
