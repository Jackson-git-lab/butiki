import { getCountry } from "@butiki/ui/lib/countries"

/**
 * Montant saisi → unités mineures de la devise de la boutique (0 décimale : « 15 000 » → 15000 ;
 * 2 décimales : « 15,5 » → 1550). Retourne null si la saisie est vide.
 */
export function parseAmount(input: string, exponent: number = getCountry().currencyExponent): number | null {
  if (exponent === 0) {
    const digits = input.replace(/\D+/g, "")
    return digits ? Number(digits) : null
  }
  // Le dernier « . » ou « , » sépare les décimales ; tout le reste n'est que groupement.
  const cut = Math.max(input.lastIndexOf("."), input.lastIndexOf(","))
  const whole = (cut < 0 ? input : input.slice(0, cut)).replace(/\D+/g, "")
  const fraction = cut < 0 ? "" : input.slice(cut + 1).replace(/\D+/g, "")
  if (!whole && !fraction) return null
  return Number(whole || "0") * 10 ** exponent + Number(fraction.slice(0, exponent).padEnd(exponent, "0"))
}

/** Unités mineures → texte de saisie : 1550 → « 15,50 » (2 décimales) ; 15000 → « 15 000 » (0 décimale). */
export function formatAmount(minor: number, exponent: number = getCountry().currencyExponent): string {
  return new Intl.NumberFormat("fr-FR", { minimumFractionDigits: exponent, maximumFractionDigits: exponent }).format(
    minor / 10 ** exponent,
  )
}
