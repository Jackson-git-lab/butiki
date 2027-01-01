package ci.butiki.commerce.catalog;

import org.springframework.stereotype.Service;

/** Les signalements pour le tableau de bord de l'administration. */
@Service
public class ReportFigures {

    private final ReportModeration moderation;

    ReportFigures(ReportModeration moderation) {
        this.moderation = moderation;
    }

    /** Signalements à traiter, toutes boutiques confondues. */
    public long open() {
        return moderation.list(ReportStatus.OPEN, 1, 0).total();
    }
}
