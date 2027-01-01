/**
 * Journal de l'administration : chaque module garde le sien, dans la transaction de l'action, et l'application les
 * réunit à la lecture (ADR 0003 : aucun module ne lit les tables d'un autre).
 */
package ci.butiki.commerce.audit;
