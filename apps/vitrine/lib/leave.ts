/** Quitte la boutique pour une page extérieure (module à part : la navigation se remplace dans les tests). */
export function leaveFor(url: string) {
  window.location.assign(url)
}
