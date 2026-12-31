const MAX_BYTES = 2_000_000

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

/** Logo de la boutique en data URI (png, jpeg, gif), ou null : médias seulement, sans redirection, petit. */
export async function fetchLogo(url: string | null | undefined): Promise<string | null> {
  const root = mediaRoot()
  if (!url || !root) return null
  try {
    const target = new URL(url)
    if (!target.href.startsWith(root)) return null
    // Pas de cache de données Next : il lirait la réponse entière avant la borne. L'icône, elle, est mise en cache.
    const response = await fetch(target, { redirect: "error", cache: "no-store", signal: AbortSignal.timeout(3000) })
    const type = response.headers.get("Content-Type")?.split(";")[0] ?? ""
    if (!response.ok || !/^image\/(png|jpeg|gif)$/.test(type)) return null
    const bytes = await readBounded(response)
    return bytes && `data:${type};base64,${bytes.toString("base64")}`
  } catch {
    return null
  }
}
