package ci.butiki.commerce.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

record ProductResponse(
        UUID id,
        String sku,
        String name,
        String description,
        long priceAmount,
        Long compareAtAmount,
        String currency,
        ProductStatus status,
        UUID categoryId,
        Map<String, String> attributes,
        int stockQuantity,
        int lowStockThreshold,
        boolean lowStock,
        List<Variant> variants,
        List<ProductImage> images,
        long version,
        Instant createdAt,
        Instant updatedAt,
        ProductModerationStatus moderationStatus,
        String moderationReason,
        Instant moderatedAt) {

    record Variant(UUID id, Map<String, String> options, String sku, Long priceAmount, int stockQuantity) {}

    static ProductResponse of(Product p) {
        return new ProductResponse(
                p.getId(),
                p.getSku(),
                p.getName(),
                p.getDescription(),
                p.getPriceAmount(),
                p.getCompareAtAmount(),
                p.getCurrency(),
                p.getStatus(),
                p.getCategoryId(),
                p.getAttributes(),
                p.getStockQuantity(),
                p.getLowStockThreshold(),
                p.isLowStock(),
                p.getVariants().stream()
                        .map(v -> new Variant(
                                v.getId(), v.getOptions(), v.getSku(), v.getPriceAmount(), v.getStockQuantity()))
                        .toList(),
                p.getImages(),
                p.getVersion() == null ? 0 : p.getVersion(),
                p.getCreatedAt(),
                p.getUpdatedAt(),
                p.getModerationStatus(),
                p.getModerationReason(),
                p.getModeratedAt());
    }
}
