package ci.butiki.commerce.shop;

import java.util.List;
import java.util.UUID;

/** Nouvel ordre des bannières ou des emplacements : tous leurs identifiants, le premier en tête. */
public record AdOrderRequest(AdKind kind, List<UUID> ids) {}
