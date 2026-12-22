package ci.butiki.commerce.orders;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Signaux de risque ({@code butiki.risk.*}).
 *
 * @param ipKey clé de l'empreinte de l'adresse IP des commandes ({@code RISK_IP_KEY}) ; en production, le service
 *     refuse de démarrer si elle manque, est trop courte ou garde la valeur d'exemple
 */
@ConfigurationProperties("butiki.risk")
record RiskProperties(
        @DefaultValue("dev-seulement-a-remplacer") String ipKey) {}
