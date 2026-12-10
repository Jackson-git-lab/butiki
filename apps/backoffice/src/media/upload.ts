import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Media = components["schemas"]["MediaResponse"]

export const ACCEPTED_TYPES = ["image/jpeg", "image/png", "image/webp"] as const
export const MAX_BYTES = 10 * 1024 * 1024

/** Refus avant tout envoi, ou échec du traitement côté serveur. */
export class UploadError extends Error {
  constructor(readonly code: "type" | "size" | "network" | "unreadable") {
    super(code)
  }
}

interface Options {
  /** De 0 à 1, pendant l'envoi du fichier. */
  onProgress?: (ratio: number) => void
  signal?: AbortSignal
  /** Attente entre deux lectures du média pendant son traitement. */
  pollMs?: number
}

/**
 * Envoie une image en trois temps : URL signée demandée à l'API, fichier envoyé directement au stockage (avec
 * progression), puis confirmation ; on relit ensuite le média jusqu'à ce que ses tailles soient prêtes.
 */
export async function uploadImage(shopId: string, file: File, options: Options = {}): Promise<Media> {
  if (!(ACCEPTED_TYPES as readonly string[]).includes(file.type)) throw new UploadError("type")
  if (file.size > MAX_BYTES) throw new UploadError("size")
  const path = { shopId }

  const upload = await call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/media", {
        params: { path },
        body: { contentType: file.type, sizeBytes: file.size },
      }),
    ),
  )
  await put(upload.uploadUrl!, file, upload.headers ?? {}, options)

  const mediaId = upload.mediaId!
  let media = await call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/media/{mediaId}/complete", { params: { path: { ...path, mediaId } } }),
    ),
  )
  while (media.status === "PROCESSING" || media.status === "PENDING_UPLOAD") {
    await wait(options.pollMs ?? 800, options.signal)
    media = await call(() =>
      withRefresh(() =>
        api.commerce.GET("/shops/{shopId}/media/{mediaId}", { params: { path: { ...path, mediaId } } }),
      ),
    )
  }
  if (media.status === "FAILED") throw new UploadError("unreadable")
  return media
}

/** La plus grande taille générée : pour un logo ou une bannière, le navigateur réduit au besoin. */
export function largestUrl(media: Media): string | null {
  const sizes = [...(media.sizes ?? [])].sort((a, b) => (b.width ?? 0) - (a.width ?? 0))
  return sizes[0]?.url ?? null
}

// fetch ne donne pas la progression d'un envoi : XMLHttpRequest, si.
function put(url: string, file: File, headers: Record<string, string>, { onProgress, signal }: Options) {
  return new Promise<void>((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open("PUT", url)
    for (const [name, value] of Object.entries(headers)) xhr.setRequestHeader(name, value)
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable) onProgress?.(e.loaded / e.total)
    }
    xhr.onload = () => (xhr.status >= 200 && xhr.status < 300 ? resolve() : reject(new UploadError("network")))
    xhr.onerror = () => reject(new UploadError("network"))
    xhr.onabort = () => reject(new DOMException("Envoi annulé", "AbortError"))
    signal?.addEventListener("abort", () => xhr.abort(), { once: true })
    xhr.send(file)
  })
}

function wait(ms: number, signal?: AbortSignal) {
  return new Promise<void>((resolve, reject) => {
    const timer = setTimeout(resolve, ms)
    signal?.addEventListener(
      "abort",
      () => {
        clearTimeout(timer)
        reject(new DOMException("Envoi annulé", "AbortError"))
      },
      { once: true },
    )
  })
}
