package ci.butiki.payments;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** L'argent reste au propriétaire : aucune route de boutique de Paiements n'est ouverte à un employé. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestTokens.class})
class StaffRoutesTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @Test
    void everyShopRouteIsForTheOwnerOnly() {
        List<String> checked = new ArrayList<>();

        mappings.getHandlerMethods().forEach((info, handler) -> {
            if (info.getPatternValues().stream().noneMatch(p -> p.startsWith("/shops/{shopId}/"))) {
                return;
            }
            PreAuthorize rule = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
            if (rule == null) {
                rule = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
            }
            assertThat(rule).as(info.toString()).isNotNull();
            assertThat(rule.value()).as(info.toString()).isEqualTo("@shopAccess.owns(#shopId)");
            checked.add(info.toString());
        });

        assertThat(checked).isNotEmpty();
    }
}
