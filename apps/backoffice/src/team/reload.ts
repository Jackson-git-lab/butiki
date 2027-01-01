/**
 * Recharge l'application sur une page : après un changement de boutique, rien de l'ancienne ne doit rester en
 * mémoire.
 */
export function reloadAt(path: string) {
  window.location.assign(path)
}
