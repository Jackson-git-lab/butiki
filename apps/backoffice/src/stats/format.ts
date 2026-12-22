/** Un jour du calendrier, sans fuseau : la date reçue est déjà celle de la boutique. */
export function formatDay(day: string, language: string, options: Intl.DateTimeFormatOptions) {
  return new Intl.DateTimeFormat(language, { ...options, timeZone: "UTC" }).format(new Date(`${day}T00:00:00Z`))
}
