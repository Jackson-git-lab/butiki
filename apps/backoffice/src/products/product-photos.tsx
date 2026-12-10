import { ArrowLeft01Icon, ArrowRight01Icon, Delete02Icon, ImageAdd01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Button } from "@butiki/ui/components/ui/button"
import { Progress } from "@butiki/ui/components/ui/progress"
import { cn } from "@butiki/ui/lib/utils"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { ACCEPTED_TYPES, largestUrl, uploadImage, UploadError } from "../media/upload"
import type { ProductImage } from "./products-api"

export const MAX_PHOTOS = 8

interface Pending {
  key: string
  name: string
  preview: string
  progress: number
  error?: string
}

interface Props {
  shopId: string
  value: ProductImage[]
  /** Nouvelle liste (ordre, retrait). */
  onChange: (images: ProductImage[]) => void
  /** Une photo vient d'être envoyée : à ajouter à la fin. */
  onAdd: (image: ProductImage) => void
}

let seq = 0

/**
 * Photos d'un produit : envoi de plusieurs fichiers à la fois avec leur progression, ordre modifiable au clavier,
 * retrait. La première photo est la photo principale.
 */
export function ProductPhotos({ shopId, value, onChange, onAdd }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products.photos" })
  const { t: tMedia } = useTranslation(undefined, { keyPrefix: "backoffice.media" })
  const [pending, setPending] = useState<Pending[]>([])
  const [message, setMessage] = useState("")
  const input = useRef<HTMLInputElement>(null)
  const aborts = useRef(new Set<AbortController>())

  useEffect(() => {
    const running = aborts.current
    return () => running.forEach((c) => c.abort())
  }, [])

  const patch = (key: string, change: Partial<Pending>) =>
    setPending((list) => list.map((p) => (p.key === key ? { ...p, ...change } : p)))

  async function send(file: File) {
    const key = `photo-${seq++}`
    const preview = URL.createObjectURL(file)
    setPending((list) => [...list, { key, name: file.name, preview, progress: 0 }])
    const controller = new AbortController()
    aborts.current.add(controller)
    try {
      const media = await uploadImage(shopId, file, {
        signal: controller.signal,
        onProgress: (progress) => patch(key, { progress }),
      })
      onAdd({ mediaId: media.id, url: largestUrl(media) ?? undefined, srcset: media.srcset ?? undefined })
      setPending((list) => list.filter((p) => p.key !== key))
      URL.revokeObjectURL(preview)
    } catch (e) {
      if (e instanceof DOMException && e.name === "AbortError") return
      patch(key, { error: tMedia(`errors.${e instanceof UploadError ? e.code : "network"}`) })
    } finally {
      aborts.current.delete(controller)
    }
  }

  function pick(files: FileList | null) {
    const list = Array.from(files ?? [])
    const room = MAX_PHOTOS - value.length - pending.filter((p) => !p.error).length
    list.slice(0, Math.max(0, room)).forEach((f) => void send(f))
    if (list.length > room) setMessage(t("tooMany", { max: MAX_PHOTOS }))
    if (input.current) input.current.value = ""
  }

  function move(from: number, to: number) {
    if (to < 0 || to >= value.length) return
    const next = [...value]
    const [item] = next.splice(from, 1)
    next.splice(to, 0, item!)
    onChange(next)
    setMessage(to === 0 ? t("madeMain") : t("moved", { position: to + 1 }))
  }

  function dismiss(key: string) {
    setPending((list) => {
      const item = list.find((p) => p.key === key)
      if (item) URL.revokeObjectURL(item.preview)
      return list.filter((p) => p.key !== key)
    })
  }

  return (
    <div className="flex flex-col gap-3">
      <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4 sm:gap-3" aria-label={t("list")}>
        {value.map((img, i) => (
          <li
            key={img.mediaId}
            className={cn(
              "group relative aspect-square overflow-hidden rounded-xl bg-muted shadow-[inset_0_0_0_1px_var(--border)]",
              i === 0 && "col-span-2 row-span-2",
            )}
          >
            <img
              src={img.url}
              srcSet={img.srcset}
              sizes={i === 0 ? "(min-width: 640px) 320px, 66vw" : "(min-width: 640px) 160px, 33vw"}
              alt={i === 0 ? t("mainAlt") : t("alt", { position: i + 1 })}
              className="size-full object-cover"
              decoding="async"
            />
            {i === 0 && (
              <span className="absolute top-2 left-2 rounded-md bg-background/90 px-2 py-0.5 text-xs font-medium">
                {t("main")}
              </span>
            )}
            <div className="absolute inset-x-1 bottom-1 flex justify-end gap-1">
              <Button
                type="button"
                size="icon"
                variant="secondary"
                className="size-8"
                disabled={i === 0}
                aria-label={t("moveBefore", { position: i + 1 })}
                onClick={() => move(i, i - 1)}
              >
                <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
              </Button>
              <Button
                type="button"
                size="icon"
                variant="secondary"
                className="size-8"
                disabled={i === value.length - 1}
                aria-label={t("moveAfter", { position: i + 1 })}
                onClick={() => move(i, i + 1)}
              >
                <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} />
              </Button>
              <Button
                type="button"
                size="icon"
                variant="secondary"
                className="size-8"
                aria-label={t("remove", { position: i + 1 })}
                onClick={() => {
                  onChange(value.filter((_, j) => j !== i))
                  setMessage(t("removed"))
                }}
              >
                <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
              </Button>
            </div>
          </li>
        ))}
        {pending.map((p) => (
          <li key={p.key} className="relative aspect-square overflow-hidden rounded-xl bg-muted">
            <img src={p.preview} alt="" className="size-full object-cover opacity-50" />
            <div className="absolute inset-x-2 bottom-2 flex flex-col gap-1">
              {p.error ? (
                <>
                  <p role="alert" className="rounded bg-background/90 px-1.5 py-1 text-xs text-danger">
                    {p.error}
                  </p>
                  <Button type="button" size="sm" variant="secondary" onClick={() => dismiss(p.key)}>
                    {t("dismiss")}
                  </Button>
                </>
              ) : (
                <Progress value={Math.round(p.progress * 100)} aria-label={t("uploading", { name: p.name })} />
              )}
            </div>
          </li>
        ))}
        {value.length + pending.length < MAX_PHOTOS && (
          <li className={cn(value.length === 0 && pending.length === 0 && "col-span-2 row-span-2")}>
            <label
              htmlFor="product-photos"
              className="grid aspect-square cursor-pointer place-items-center rounded-xl border border-dashed border-input text-center text-sm text-muted-foreground hover:bg-muted/60"
            >
              <span className="flex flex-col items-center gap-1.5 p-2">
                <HugeiconsIcon icon={ImageAdd01Icon} strokeWidth={2} className="size-6" />
                {t("add")}
              </span>
            </label>
          </li>
        )}
      </ul>
      <input
        ref={input}
        id="product-photos"
        type="file"
        multiple
        accept={ACCEPTED_TYPES.join(",")}
        className="sr-only"
        onChange={(e) => pick(e.target.files)}
      />
      <p className="text-xs text-muted-foreground">{t("hint", { max: MAX_PHOTOS })}</p>
      <p className="sr-only" aria-live="polite">
        {message}
      </p>
    </div>
  )
}
