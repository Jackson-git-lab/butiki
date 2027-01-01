/**
 * Témoin sans secret, lisible par le navigateur : un compte acheteur est connecté sur cette boutique. Il évite aux
 * invités tout appel de plus.
 */
export const BUYER_WITNESS = "butiki_client_connu"

export const buyerSignedIn = () =>
  typeof document !== "undefined" && document.cookie.split("; ").includes(`${BUYER_WITNESS}=1`)
