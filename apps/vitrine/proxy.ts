import { NextResponse, type NextRequest } from "next/server"
import { resolveDomain } from "./lib/domains"
import { hostName, isPlatformHost, shopOrigin, shopSlugFromHost } from "./lib/host"

/**
 * Résolution de la boutique par le nom d'hôte : maboutique.butiki.ci/produits devient, en interne,
 * /boutique/maboutique/produits. L'adresse vue par le client ne change pas.
 *
 * Un domaine personnalisé secondaire renvoie vers le principal (308) ; après la perte de l'offre, vers le
 * sous-domaine (302). Un hôte inconnu reçoit 404.
 */
export async function proxy(request: NextRequest) {
  const host = request.headers.get("host")
  const slug = shopSlugFromHost(host)
  if (slug) return rewriteTo(request, slug)
  if (isPlatformHost(host)) return NextResponse.next()

  const name = hostName(host)!
  const found = await resolveDomain(name)
  if (found.kind === "unavailable") return new NextResponse("Service unavailable", { status: 503 })
  if (found.kind === "unknown") return new NextResponse("Not found", { status: 404 })
  const { slug: shop, primaryHost } = found.shop
  const path = `${request.nextUrl.pathname}${request.nextUrl.search}`
  if (!primaryHost) return NextResponse.redirect(`${shopOrigin(shop)}${path}`, 302)
  if (primaryHost !== name) return NextResponse.redirect(`https://${primaryHost}${path}`, 308)
  return rewriteTo(request, shop)
}

function rewriteTo(request: NextRequest, slug: string) {
  const url = request.nextUrl.clone()
  url.pathname = `/boutique/${slug}${url.pathname === "/" ? "" : url.pathname}`
  return NextResponse.rewrite(url)
}

export const config = {
  // Ni les fichiers de Next, ni l'API de régénération, ni les fichiers statiques. Le jeton d'un lien de paiement
  // contient un point : il ne doit pas passer pour l'extension d'un fichier.
  // robots.txt et sitemap.xml sont propres à chaque boutique : ils suivent le même chemin que les pages.
  matcher: [
    "/((?!_next/|api/|favicon.ico|robots.txt|.*\\.[a-z0-9]+$).*)",
    "/paiement/:token*",
    "/robots.txt",
    "/sitemap.xml",
  ],
}
