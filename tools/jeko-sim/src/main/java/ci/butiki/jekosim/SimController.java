package ci.butiki.jekosim;

import static ci.butiki.jekosim.SimState.map;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Commandes du simulateur, sans équivalent chez Jèko : pannes, inspection, remise à zéro. */
@RestController
class SimController {

    private final SimState state;
    private final Faults faults;
    private final Webhooks webhooks;
    private final ButikiStore butiki;
    private final JsonMapper mapper;

    SimController(SimState state, Faults faults, Webhooks webhooks, ButikiStore butiki, JsonMapper mapper) {
        this.state = state;
        this.faults = faults;
        this.webhooks = webhooks;
        this.butiki = butiki;
        this.mapper = mapper;
    }

    @PostMapping("/sim/faults")
    @ResponseStatus(HttpStatus.CREATED)
    void fault(@RequestBody Faults.Fault fault) {
        faults.add(fault);
    }

    @GetMapping("/sim/state")
    JsonNode state() {
        synchronized (state) {
            Map<String, Object> view = map(
                    "businesses", state.businesses.values(),
                    "contacts", state.contacts.values(),
                    "paymentRequests", state.paymentRequests.values(),
                    "transfers",
                            state.transfers.values().stream()
                                    .map(SimState.Transfer::view)
                                    .toList(),
                    "transactions", state.transactions,
                    "complianceVerifications", state.compliances.values(),
                    "webhooks", webhooks.deliveries(),
                    "faults", faults.pending(),
                    "rateLimited", faults.rateLimited());
            // Sérialisé sous le verrou : l'état peut changer ensuite.
            return mapper.valueToTree(view);
        }
    }

    @PostMapping("/sim/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset() {
        synchronized (state) {
            state.reset();
            faults.reset();
            webhooks.reset();
            butiki.create();
        }
    }
}
