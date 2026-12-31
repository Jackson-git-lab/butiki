const MAX_BYTES = 2_000_000
/** Une image de quelques Ko peut annoncer des milliards de pixels : au-delà, elle n'est pas décodée. */
const MAX_PIXELS = 16_000_000
/** Côté de la plus grande icône servie. */
const MAX_SIDE = 512

/** Racine des médias : la seule adresse que le serveur de la vitrine accepte d'appeler pour un logo. */
function mediaRoot(): string | null {
  const configured =
    process.env.MEDIA_PUBLIC_URL ?? (process.env.NODE_ENV === "production" ? "" : "http://localhost:3902")
  try {
    return new URL(configured).href.replace(/\/+$/, "") + "/"
  } catch {
    return null
  }
}

/** Lit le corps sans jamais garder plus que la taille permise, quoi qu'annonce la réponse. */
async function readBounded(response: Response): Promise<Buffer | null> {
  if (Number(response.headers.get("Content-Length") ?? 0) > MAX_BYTES || !response.body) return null
  const reader = response.body.getReader()
  const chunks: Uint8Array[] = []
  let size = 0
  for (;;) {
    const { done, value } = await reader.read()
    if (done) return Buffer.concat(chunks)
    size += value.byteLength
    if (size > MAX_BYTES) {
      await reader.cancel()
      return null
    }
    chunks.push(value)
  }
}

/**
 * Le moteur de rendu des icônes ne sait pas lire le WebP : réécrit en PNG, pas plus grand que l'icône. La signature est
 * vérifiée d'abord, pour ne donner au décodeur que du WebP, quel que soit le type annoncé.
 */
async function webpToPng(bytes: Buffer): Promise<Buffer | null> {
  if (bytes.toString("latin1", 0, 4) !== "RIFF" || bytes.toString("latin1", 8, 12) !== "WEBP") return null
  const { default: sharp } = await import("sharp")
  return sharp(bytes, { limitInputPixels: MAX_PIXELS })
    .resize(MAX_SIDE, MAX_SIDE, { fit: "inside", withoutEnlargement: true })
    .png()
    .toBuffer()
}

/** Logo de la boutique en data URI (png, jpeg, gif ; le WebP devient PNG), ou null : médias seulement, sans redirection, petit. */
export async function fetchLogo(url: string | null | undefined): Promise<string | null> {
  const root = mediaRoot()
  if (!url || !root) return null
  try {
    const target = new URL(url)
    if (!target.href.startsWith(root)) return null
    // Pas de cache de données Next : il lirait la réponse entière avant la borne. L'icône, elle, est mise en cache.
    const response = await fetch(target, { redirect: "error", cache: "no-store", signal: AbortSignal.timeout(3000) })
    const type = response.headers.get("Content-Type")?.split(";")[0] ?? ""
    if (!response.ok || !/^image\/(png|jpeg|gif|webp)$/.test(type)) return null
    const bytes = await readBounded(response)
    if (!bytes) return null
    const image = type === "image/webp" ? await webpToPng(bytes) : bytes
    return image && `data:${type === "image/webp" ? "image/png" : type};base64,${image.toString("base64")}`
  } catch {
    return null
  }
}
