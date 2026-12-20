package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Une commande dans la liste du commerçant. */
public record OrderSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod paymentMethod,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        String customerName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String customerPhone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int itemCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long discountAmount,
        String promoCode) {

    static OrderSummary of(Order order) {
        Customer customer = order.getCustomer();
        return new OrderSummary(
                order.getId(),
                order.getNumber(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getCreatedAt(),
                customer.name(),
                customer.phone(),
                order.getLines().stream().mapToInt(OrderLine::getQuantity).sum(),
                order.getTotalAmount(),
                order.getCurrency(),
                order.getDiscountAmount(),
                order.getPromoCode());
    }
}
