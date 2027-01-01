import { Button } from "@butiki/ui/components/ui/button"
import { Progress } from "@butiki/ui/components/ui/progress"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { ACCEPTED_TYPES, largestUrl, uploadImage, UploadError } from "./upload"

interface Props {
  id: string
  shopId: string
  /** Adresse de l'image actuelle, ou `null`. */
  value: string | null
  onChange: (url: string | null) => void
  /** Identifiant du média envoyé, quand l'adresse seule ne suffit pas. Appelé avant `onChange`. */
  onUploaded?: (mediaId: string) => void
  /** Classes de l'aperçu (carré pour un logo, large pour une bannière). */
  previewClassName?: string
}

/** Une image (logo, bannière) : choix, envoi avec progression, aperçu, retrait. */
export function ImageField({ id, shopId, value, onChange, previewClassName = "size-20", onUploaded }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.media" })
  const [progress, setProgress] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const input = useRef<HTMLInputElement>(null)
  const abort = useRef<AbortController | null>(null)

  useEffect(() => () => abort.current?.abort(), [])

  async function pick(file: File | undefined) {
    if (!file) return
    abort.current?.abort()
    const controller = new AbortController()
    abort.current = controller
    setError(null)
    setProgress(0)
    try {
      const media = await uploadImage(shopId, file, { onProgress: setProgress, signal: controller.signal })
      onUploaded?.(media.id!)
      onChange(largestUrl(media))
    } catch (e) {
      if (e instanceof DOMException && e.name === "AbortError") return
      const code = e instanceof UploadError ? e.code : "network"
      setError(t(`errors.${code}`))
    } finally {
      if (abort.current === controller) setProgress(null)
      if (input.current) input.current.value = ""
    }
  }

  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-3">
        {value ? (
          <img src={value} alt="" className={`${previewClassName} rounded-lg bg-muted object-cover`} />
        ) : (
          <span
            className={`${previewClassName} rounded-lg bg-muted shadow-[inset_0_0_0_1px_var(--border)]`}
            aria-hidden
          />
        )}
        <input
          ref={input}
          id={id}
          type="file"
          accept={ACCEPTED_TYPES.join(",")}
          className="sr-only"
          onChange={(e) => void pick(e.target.files?.[0])}
        />
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={progress !== null}
          onClick={() => input.current?.click()}
        >
          {value ? t("replace") : t("choose")}
        </Button>
        {value && progress === null && (
          <Button type="button" variant="ghost" size="sm" onClick={() => onChange(null)}>
            {t("remove")}
          </Button>
        )}
      </div>
      {progress !== null && (
        <div className="flex items-center gap-2" role="status">
          <Progress value={Math.round(progress * 100)} className="max-w-48" aria-label={t("uploading")} />
          <span className="text-xs text-muted-foreground tabular-nums">
            {progress < 1 ? t("percent", { value: Math.round(progress * 100) }) : t("processing")}
          </span>
        </div>
      )}
      {error && (
        <p role="alert" className="text-sm text-danger">
          {error}
        </p>
      )}
    </div>
  )
}
