import { buildManifest } from "../../../../lib/pwa"
import { loadShop } from "../../../../lib/storefront"

/** Manifeste web de la boutique, lu depuis ses données publiques ; Butiki si la boutique est introuvable. */
export async function GET(_request: Request, { params }: { params: Promise<{ slug: string }> }) {
  const shop = await loadShop((await params).slug).catch(() => null)
  return new Response(JSON.stringify(buildManifest(shop?.published ? shop : null)), {
    headers: {
      "Content-Type": "application/manifest+json; charset=utf-8",
      "Cache-Control": "public, max-age=300, stale-while-revalidate=3600",
    },
  })
}
