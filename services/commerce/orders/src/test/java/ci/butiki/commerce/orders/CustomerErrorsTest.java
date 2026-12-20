package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.orders.CustomerRejectedException.Reason;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class CustomerErrorsTest {

    private final CustomerErrors errors = new CustomerErrors();

    @ParameterizedTest
    @CsvSource({
        "INVALID,400,customer.invalid",
        "NOT_FOUND,404,customer.not-found",
        "EMAIL_TAKEN,409,customer.email-taken",
        "ERASED,409,customer.erased",
        "CONFLICT,409,customer.conflict"
    })
    void eachReasonHasItsStatusAndCode(Reason reason, int status, String code) {
        var response = errors.rejected(new CustomerRejectedException(reason, List.of("name")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.valueOf(status));
        assertThat(response.getBody().getProperties())
                .containsEntry("code", code)
                .containsEntry("fields", List.of("name"));
    }

    @org.junit.jupiter.api.Test
    void concurrentEditsAndUnreadableInputAreMapped() {
        var conflict = errors.concurrent(new ObjectOptimisticLockingFailureException(ShopCustomer.class, "x"));
        assertThat(conflict.getBody().getProperties()).containsEntry("code", "customer.conflict");
        assertThat(errors.unreadable(null).getBody().getProperties()).containsEntry("code", "customer.invalid");
        assertThat(errors.badPath(null).getBody().getProperties()).containsEntry("code", "customer.not-found");
    }
}
