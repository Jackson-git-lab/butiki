import { revalidateTag } from "next/cache"
import { shopTag } from "../../../lib/storefront"

/**
 * Appelé par Commerce après un changement (produit, apparence, publication) : les pages de la boutique sont
 * régénérées à la prochaine visite, sans attendre les 60 s.
 */
export async function POST(request: Request) {
  const expected = process.env.REVALIDATE_TOKEN
  if (!expected || request.headers.get("x-revalidate-token") !== expected) {
    return Response.json({ code: "auth.required" }, { status: 401 })
  }
  const body = (await request.json().catch(() => null)) as { slug?: unknown } | null
  const slug = typeof body?.slug === "string" ? body.slug : null
  if (!slug || !/^[a-z0-9-]{1,63}$/.test(slug)) {
    return Response.json({ code: "slug.invalid" }, { status: 400 })
  }
  // expire: 0 : l'ancienne version n'est plus servie, même pendant la régénération.
  revalidateTag(shopTag(slug), { expire: 0 })
  return new Response(null, { status: 204 })
}
