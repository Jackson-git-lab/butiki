const DAY = 86_400_000

/** Montant saisi en unités de la devise, rendu en unités mineures ; `null` s'il n'est pas valide. */
export function toMinor(text: string, exponent: number): number | null {
  const match = /^(\d{1,9})(?:[.,](\d+))?$/.exec(text.replace(/\s/g, ""))
  const decimals = match?.[2] ?? ""
  if (!match || decimals.length > exponent) return null
  const amount = Number(match[1] + decimals.padEnd(exponent, "0"))
  return amount > 0 ? amount : null
}

/**
 * Première date acceptée, au format d'un champ date (jours comptés en UTC, comme la date envoyée à minuit) : demain
 * pour le premier prix d'une devise, sinon après le préavis.
 */
export function earliestDate(noticeDays: number, first: boolean, now = Date.now()) {
  return new Date(now + ((first ? 0 : noticeDays) + 1) * DAY).toISOString().slice(0, 10)
}
