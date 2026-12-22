package ci.butiki.commerce.shop;

import java.util.Set;

/** Ce que l'administrateur demande ; chaque action n'est permise que depuis certains statuts. */
public enum ModerationAction {
    SUSPEND(ModerationStatus.SUSPENDED, Set.of(ModerationStatus.ACTIVE)),
    BAN(ModerationStatus.BANNED, Set.of(ModerationStatus.ACTIVE, ModerationStatus.SUSPENDED)),
    REACTIVATE(ModerationStatus.ACTIVE, Set.of(ModerationStatus.SUSPENDED, ModerationStatus.BANNED));

    private final ModerationStatus target;
    private final Set<ModerationStatus> from;

    ModerationAction(ModerationStatus target, Set<ModerationStatus> from) {
        this.target = target;
        this.from = from;
    }

    public ModerationStatus target() {
        return target;
    }

    public boolean allowedFrom(ModerationStatus current) {
        return from.contains(current);
    }
}
