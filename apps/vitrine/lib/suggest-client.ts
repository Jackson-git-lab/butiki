export interface Suggestion {
  productId: string
  name: string
}

export type SuggestResult =
  | { kind: "ok"; suggestions: Suggestion[] }
  /** L'offre de la boutique n'inclut pas les suggestions, ou le service est en panne : ne plus demander. */
  | { kind: "unavailable" }
  | { kind: "busy" }

/**
 * Suggestions pendant la saisie, chargées à la première frappe (import dynamique, voir components/search-box.tsx).
 * Passe par la route de la vitrine : le navigateur ne connaît pas l'API.
 */
export async function fetchSuggestions(q: string): Promise<SuggestResult> {
  try {
    const response = await fetch(`/recherche/suggestions?q=${encodeURIComponent(q)}`, {
      headers: { Accept: "application/json" },
    })
    if (response.status === 429) return { kind: "busy" }
    if (response.status === 403) return { kind: "unavailable" }
    if (!response.ok) return { kind: "ok", suggestions: [] }
    const body = (await response.json()) as { suggestions?: Suggestion[] }
    return { kind: "ok", suggestions: body.suggestions ?? [] }
  } catch {
    return { kind: "ok", suggestions: [] }
  }
}
