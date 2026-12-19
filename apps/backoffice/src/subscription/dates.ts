/** Date sans heure, dans la langue de l'interface. */
export function formatDay(iso: string, language: string) {
  return new Date(iso).toLocaleDateString(language, { dateStyle: "long" })
}

const DAY = 86_400_000

/** Jours entiers restants, au plus tôt 0 : « dernier jour » le jour de la fin. */
export function daysLeft(endsAt: string, now = Date.now()) {
  return Math.max(0, Math.ceil((new Date(endsAt).getTime() - now) / DAY))
}
