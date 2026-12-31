import { ImageResponse } from "next/og"
import { fetchLogo } from "../../../../../lib/logo"
import { readableOn, safeColor } from "../../../../../lib/pwa"
import { loadShop } from "../../../../../lib/storefront"

const SIZES: Record<string, { size: number; inset: number }> = {
  "180": { size: 180, inset: 0.14 },
  "192": { size: 192, inset: 0.14 },
  "512": { size: 512, inset: 0.14 },
  // Icône « maskable » : tout le motif reste dans le disque central de 80 % que les systèmes peuvent découper.
  maskable: { size: 512, inset: 0.26 },
}

/** Icône de l'application installée : le logo de la boutique sur sa couleur, ou son initiale. */
export async function GET(_request: Request, { params }: { params: Promise<{ slug: string; variant: string }> }) {
  const { slug, variant } = await params
  const spec = SIZES[variant]
  if (!spec) return new Response(null, { status: 404 })
  const shop = await loadShop(slug).catch(() => null)
  if (!shop?.published) return new Response(null, { status: 404 })
  const color = safeColor(shop.theme?.primaryColor)
  const logo = await fetchLogo(shop.theme?.logoUrl)
  const inner = Math.round(spec.size * (1 - 2 * spec.inset))
  return new ImageResponse(
    <div
      style={{
        width: "100%",
        height: "100%",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        background: color,
      }}
    >
      {logo ? (
        <img
          src={logo}
          width={inner}
          height={inner}
          style={{ objectFit: "contain", borderRadius: inner * 0.12, background: "#ffffff" }}
        />
      ) : (
        <div style={{ fontSize: inner * 0.75, fontWeight: 700, color: readableOn(color), lineHeight: 1 }}>
          {(shop.name ?? "B").slice(0, 1).toUpperCase()}
        </div>
      )}
    </div>,
    {
      width: spec.size,
      height: spec.size,
      headers: { "Cache-Control": "public, max-age=3600, stale-while-revalidate=86400" },
    },
  )
}
