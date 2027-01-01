package ci.butiki.identity.admin;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.admin.AdminRejectedException.Reason;
import ci.butiki.identity.mfa.RecoveryCodes;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Attribution des rôles de l'équipe Butiki. Les administrateurs sont verrouillés pendant la décision : deux
 * retraits simultanés ne peuvent pas, ensemble, supprimer le dernier.
 */
@Service
public class PlatformRoles {

    /** Résultat d'un changement ; {@code changed} est faux si le compte avait déjà ce rôle (rien n'est journalisé). */
    public record Result(UUID accountId, Optional<Role> previousRole, Optional<Role> role, boolean changed) {}

    private final AccountRepository accounts;
    private final PlatformRoleChangeRepository changes;
    private final RecoveryCodes codes;

    PlatformRoles(AccountRepository accounts, PlatformRoleChangeRepository changes, RecoveryCodes codes) {
        this.accounts = accounts;
        this.changes = changes;
        this.codes = codes;
    }

    /**
     * @param actorId administrateur qui agit (compte du jeton)
     * @param role nouveau rôle, {@code null} pour retirer le rôle de plateforme
     * @param reason motif de 3 à 500 caractères, gardé au journal
     * @param ip adresse du client : seule son empreinte est gardée
     */
    @Transactional
    public Result change(UUID actorId, UUID accountId, Role role, String reason, String ip) {
        if (role != null && !role.isPlatformRole()) {
            throw new AdminRejectedException(Reason.INVALID_ROLE);
        }
        if (actorId.equals(accountId)) {
            throw new AdminRejectedException(Reason.SELF_CHANGE);
        }
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.length() < 3 || cleaned.length() > 500) {
            throw new AdminRejectedException(Reason.INVALID_REASON);
        }
        List<Account> admins = accounts.lockAdmins();
        Account target =
                accounts.lockById(accountId).orElseThrow(() -> new AdminRejectedException(Reason.ACCOUNT_NOT_FOUND));
        Optional<Role> previous = target.platformRole();
        if (previous.equals(Optional.ofNullable(role))) {
            return new Result(accountId, previous, previous, false);
        }
        if (previous.orElse(null) == Role.ADMIN && admins.size() <= 1) {
            throw new AdminRejectedException(Reason.LAST_ADMIN);
        }
        if (role != null && !target.isActive()) {
            throw new AdminRejectedException(Reason.ACCOUNT_NOT_ACTIVE);
        }
        target.assignPlatformRole(role);
        accounts.save(target);
        changes.save(new PlatformRoleChange(
                actorId, accountId, previous.orElse(null), role, cleaned, ip == null ? null : codes.ipHash(ip)));
        return new Result(accountId, previous, Optional.ofNullable(role), true);
    }
}
