import { MAX_QUERY } from "../../../../../lib/search"
import { loadSuggestions } from "../../../../../lib/search-api"

/**
 * Suggestions de la barre de recherche : le navigateur ne voit pas l'API (voir lib/storefront.ts), cette route la
 * relaie. Les statuts de l'API (403 : offre sans recherche avancée, 429 : trop de requêtes) sont rendus tels quels.
 */
export async function GET(request: Request, { params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params
  const q = new URL(request.url).searchParams.get("q") ?? ""
  if (q.length > MAX_QUERY) return Response.json({ code: "search.invalid" }, { status: 400 })
  try {
    const upstream = await loadSuggestions(slug, q, request.headers.get("x-forwarded-for"))
    const headers = new Headers({ "Cache-Control": "no-store" })
    const retryAfter = upstream.headers.get("Retry-After")
    if (retryAfter) headers.set("Retry-After", retryAfter)
    if (upstream.ok) return Response.json(await upstream.json(), { headers })
    return Response.json(
      { code: upstream.status === 429 ? "search.too-many" : "search.unavailable" },
      {
        status: upstream.status === 403 || upstream.status === 429 ? upstream.status : 502,
        headers,
      },
    )
  } catch {
    return Response.json({ code: "search.unavailable" }, { status: 502, headers: { "Cache-Control": "no-store" } })
  }
}
