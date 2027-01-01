package ci.butiki.commerce.shop;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.InitialDirContext;

/** DNS du JDK (JNDI), sur les résolveurs configurés plutôt que sur celui de la machine. */
class JndiDnsLookup implements DnsLookup {

    private final String providers;
    private final Duration timeout;

    JndiDnsLookup(List<String> resolvers, Duration timeout) {
        this.providers = String.join(
                " ", resolvers.stream().map(resolver -> "dns://" + resolver).toList());
        this.timeout = timeout;
    }

    @Override
    public List<String> lookup(String name, String type) {
        var environment = new Hashtable<String, String>();
        environment.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        environment.put("java.naming.provider.url", providers);
        environment.put("com.sun.jndi.dns.timeout.initial", Long.toString(timeout.toMillis()));
        environment.put("com.sun.jndi.dns.timeout.retries", "1");
        try {
            var context = new InitialDirContext(environment);
            try {
                Attribute attribute =
                        context.getAttributes(name, new String[] {type}).get(type);
                if (attribute == null) {
                    return List.of();
                }
                var values = new ArrayList<String>(attribute.size());
                var all = attribute.getAll();
                while (all.hasMore()) {
                    values.add(all.next().toString());
                }
                return values;
            } finally {
                context.close();
            }
        } catch (NameNotFoundException absent) {
            return List.of();
        } catch (NamingException e) {
            throw new Unavailable("DNS sans réponse pour " + type + " " + name, e);
        }
    }
}
