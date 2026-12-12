package ci.butiki.notifications.template;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ajoute {@code trackingUrl} aux variables d'un message qui désigne une commande ({@code shopId}, {@code orderId},
 * {@code shopSlug}), au moment de l'écrire : le lien n'est ainsi jamais enregistré avec le message en attente.
 */
class TrackingLinkCatalog implements TemplateCatalog {

    private final TemplateCatalog templates;
    private final TrackingLinks links;

    TrackingLinkCatalog(TemplateCatalog templates, TrackingLinks links) {
        this.templates = templates;
        this.links = links;
    }

    @Override
    public String sms(String template, String locale, Map<String, String> variables) {
        return templates.sms(template, locale, withLink(variables));
    }

    @Override
    public Mail mail(String template, String locale, Map<String, String> variables) {
        return templates.mail(template, locale, withLink(variables));
    }

    private Map<String, String> withLink(Map<String, String> variables) {
        String shopId = variables.get("shopId");
        String orderId = variables.get("orderId");
        String slug = variables.get("shopSlug");
        if (shopId == null || orderId == null || slug == null) {
            return variables;
        }
        var all = new HashMap<>(variables);
        all.put("trackingUrl", links.link(UUID.fromString(shopId), UUID.fromString(orderId), slug));
        return all;
    }
}
