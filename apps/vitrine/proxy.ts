import { NextResponse, type NextRequest } from "next/server"
import { shopSlugFromHost } from "./lib/host"

/**
 * Résolution de la boutique par le nom d'hôte : maboutique.butiki.ci/produits devient, en interne,
 * /boutique/maboutique/produits. L'adresse vue par le client ne change pas.
 */
export function proxy(request: NextRequest) {
  const slug = shopSlugFromHost(request.headers.get("host"))
  if (!slug) return NextResponse.next()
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
