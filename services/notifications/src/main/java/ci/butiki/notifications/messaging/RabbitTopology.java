package ci.butiki.notifications.messaging;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exchanges et files du worker, déclarés par RabbitAdmin à la connexion. Les exchanges reprennent les arguments de
 * leurs propriétaires (commerce déclare {@code butiki.commerce}, paiements {@code butiki.payments}) : une déclaration différente serait refusée.
 */
@Configuration(proxyBeanMethods = false)
class RabbitTopology {

    static final String COMMERCE_EXCHANGE = "butiki.commerce";
    static final String PAYMENTS_EXCHANGE = "butiki.payments";
    static final String DEAD_LETTER_EXCHANGE = "butiki.dlx";

    static final String ORDER_CREATED_QUEUE = "notifications.order-created";
    static final String ORDER_CREATED_KEY = "commerce.order.created";

    static final String ORDER_STATUS_QUEUE = "notifications.order-status";
    static final String[] ORDER_STATUS_KEYS = {
        "commerce.order.paid",
        "commerce.order.preparing",
        "commerce.order.shipped",
        "commerce.order.delivered",
        "commerce.order.cancelled"
    };

    static final String CUSTOMER_ERASED_QUEUE = "notifications.customer-erased";
    static final String CUSTOMER_ERASED_KEY = "commerce.customer.erased";

    static final String PAYOUT_QUEUE = "notifications.payouts";
    static final String[] PAYOUT_KEYS = {"payments.payout.completed", "payments.payout.blocked"};

    static final String REFUND_QUEUE = "notifications.refunds";
    static final String[] REFUND_KEYS = {"payments.refund.completed", "payments.refund.blocked"};

    static final String PAYMENT_READY_QUEUE = "notifications.payment-ready";
    static final String PAYMENT_READY_KEY = "commerce.shop.payment-ready";

    static final String SHOP_CLOSED_QUEUE = "notifications.shop-closed";
    static final String ACCOUNT_CLOSED_KEY = "payments.account.closed";

    static final String SHOP_PURGE_QUEUE = "notifications.shop-purge";
    static final String PURGE_ANNOUNCED_KEY = "commerce.shop.purge-announced";

    static final String SHOP_DOMAIN_QUEUE = "notifications.shop-domain";
    static final String DOMAIN_FAILING_KEY = "commerce.shop.domain-failing";

    static final String RISK_QUEUE = "notifications.risk";
    static final String RISK_FLAGGED_KEY = "payments.risk.flagged";

    static final String SUBSCRIPTION_QUEUE = "notifications.subscriptions";
    static final String INVOICE_ISSUED_KEY = "commerce.subscription.invoice-issued";

    @Bean
    TopicExchange commerceExchange() {
        return new TopicExchange(COMMERCE_EXCHANGE, true, false);
    }

    @Bean
    TopicExchange paymentsExchange() {
        return new TopicExchange(PAYMENTS_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(DEAD_LETTER_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    Declarables orderCreatedQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(ORDER_CREATED_QUEUE, commerceExchange, deadLetterExchange, ORDER_CREATED_KEY);
    }

    @Bean
    Declarables orderStatusQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(ORDER_STATUS_QUEUE, commerceExchange, deadLetterExchange, ORDER_STATUS_KEYS);
    }

    @Bean
    Declarables customerErasedQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(CUSTOMER_ERASED_QUEUE, commerceExchange, deadLetterExchange, CUSTOMER_ERASED_KEY);
    }

    @Bean
    Declarables payoutQueues(TopicExchange paymentsExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(PAYOUT_QUEUE, paymentsExchange, deadLetterExchange, PAYOUT_KEYS);
    }

    @Bean
    Declarables refundQueues(TopicExchange paymentsExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(REFUND_QUEUE, paymentsExchange, deadLetterExchange, REFUND_KEYS);
    }

    @Bean
    Declarables paymentReadyQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(PAYMENT_READY_QUEUE, commerceExchange, deadLetterExchange, PAYMENT_READY_KEY);
    }

    @Bean
    Declarables subscriptionQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(SUBSCRIPTION_QUEUE, commerceExchange, deadLetterExchange, INVOICE_ISSUED_KEY);
    }

    @Bean
    Declarables riskQueues(TopicExchange paymentsExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(RISK_QUEUE, paymentsExchange, deadLetterExchange, RISK_FLAGGED_KEY);
    }

    @Bean
    Declarables shopClosedQueues(TopicExchange paymentsExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(SHOP_CLOSED_QUEUE, paymentsExchange, deadLetterExchange, ACCOUNT_CLOSED_KEY);
    }

    @Bean
    Declarables shopPurgeQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(SHOP_PURGE_QUEUE, commerceExchange, deadLetterExchange, PURGE_ANNOUNCED_KEY);
    }

    @Bean
    Declarables shopDomainQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(SHOP_DOMAIN_QUEUE, commerceExchange, deadLetterExchange, DOMAIN_FAILING_KEY);
    }
}
