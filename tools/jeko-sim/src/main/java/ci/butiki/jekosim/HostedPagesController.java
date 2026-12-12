package ci.butiki.jekosim;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/** Pages « hébergées par Jèko » : paiement et vérification d'identité. */
@RestController
class HostedPagesController {

    private final SimState state;
    private final Operations operations;

    HostedPagesController(SimState state, Operations operations) {
        this.state = state;
        this.operations = operations;
    }

    @GetMapping("/sim/pay/{id}")
    ResponseEntity<String> paymentPage(@PathVariable String id) {
        synchronized (state) {
            var payment = state.paymentRequests.get(id);
            if (payment == null) {
                return page(HttpStatus.NOT_FOUND, "Paiement introuvable", "");
            }
            String title = "Payer " + payment.amountCents / 100 + " F à " + state.business(payment.businessId).name;
            if (!"pending".equals(payment.status)) {
                return page(HttpStatus.OK, title, "<p>Paiement terminé : " + payment.status + "</p>");
            }
            String action = "/sim/pay/" + payment.id;
            return page(HttpStatus.OK, title, """
                    <form method="post" action="%1$s/pay">
                      <label>Numéro du payeur <input name="payer" value="+2250700000000"></label>
                      <button>Payer</button>
                    </form>
                    <form method="post" action="%1$s/fail"><button>Échouer</button></form>
                    <form method="post" action="%1$s/abandon"><button>Abandonner</button></form>
                    <form method="post" action="%1$s/pay">
                      <label>Montant en francs <input name="amount" type="number" min="1" required></label>
                      <button>Payer un autre montant</button>
                    </form>
                    """.formatted(action));
        }
    }

    @PostMapping("/sim/pay/{id}/pay")
    ResponseEntity<String> pay(
            @PathVariable String id,
            @RequestParam(defaultValue = "+2250700000000") String payer,
            @RequestParam(required = false) Long amount) {
        var target = target(id, true);
        if (target == null) {
            return page(HttpStatus.NOT_FOUND, "Paiement introuvable", "");
        }
        operations.pay(id, payer, amount == null ? null : amount * 100);
        return redirect(target);
    }

    @PostMapping("/sim/pay/{id}/fail")
    ResponseEntity<String> fail(@PathVariable String id) {
        var target = target(id, false);
        if (target == null) {
            return page(HttpStatus.NOT_FOUND, "Paiement introuvable", "");
        }
        operations.fail(id);
        return redirect(target);
    }

    @PostMapping("/sim/pay/{id}/abandon")
    ResponseEntity<String> abandon(@PathVariable String id) {
        return page(HttpStatus.OK, "Paiement abandonné", "<p>La demande reste en attente.</p>");
    }

    @GetMapping("/sim/compliance/{id}")
    ResponseEntity<String> compliancePage(@PathVariable String id) {
        synchronized (state) {
            var compliance = state.compliances.get(id);
            if (compliance == null) {
                return page(HttpStatus.NOT_FOUND, "Vérification introuvable", "");
            }
            String title = "Vérification " + compliance.type + " : " + state.business(compliance.businessId).name;
            if (!"pending".equals(compliance.status)) {
                return page(HttpStatus.OK, title, "<p>Vérification terminée : " + compliance.status + "</p>");
            }
            return page(HttpStatus.OK, title, """
                    <form method="post" action="/sim/compliance/%1$s/approve"><button>Valider</button></form>
                    <form method="post" action="/sim/compliance/%1$s/reject"><button>Refuser</button></form>
                    """.formatted(compliance.id));
        }
    }

    @PostMapping("/sim/compliance/{id}/approve")
    ResponseEntity<String> approve(@PathVariable String id) {
        return decide(id, true);
    }

    @PostMapping("/sim/compliance/{id}/reject")
    ResponseEntity<String> reject(@PathVariable String id) {
        return decide(id, false);
    }

    private ResponseEntity<String> decide(String id, boolean succeeded) {
        if (!operations.completeCompliance(id, succeeded)) {
            return page(HttpStatus.CONFLICT, "Vérification introuvable ou déjà terminée", "");
        }
        synchronized (state) {
            String callback = state.compliances.get(id).callbackUrl;
            return callback == null ? page(HttpStatus.OK, "Vérification enregistrée", "") : redirect(callback);
        }
    }

    private String target(String paymentId, boolean success) {
        synchronized (state) {
            var payment = state.paymentRequests.get(paymentId);
            if (payment == null) {
                return null;
            }
            return success ? payment.successUrl : payment.errorUrl;
        }
    }

    private static ResponseEntity<String> redirect(String url) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(URI.create(url))
                .build();
    }

    private static ResponseEntity<String> page(HttpStatus status, String title, String content) {
        String safeTitle = HtmlUtils.htmlEscape(title, "UTF-8");
        return ResponseEntity.status(status)
                .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
                .body("<!doctype html><html lang=\"fr\"><meta charset=\"utf-8\"><title>" + safeTitle
                        + "</title><body><p>Faux Jèko : aucun argent réel</p><h1>" + safeTitle + "</h1>" + content);
    }
}
