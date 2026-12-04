import * as React from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowLeft01Icon, ArrowRight01Icon, Delete02Icon, ImageAdd01Icon, MoreHorizontalIcon, StarIcon } from "@hugeicons/core-free-icons"

import { cn } from "../lib/utils"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "./ui/dropdown-menu"
import { Spinner } from "./ui/spinner"

export interface UploadedImage {
  id: string
  src: string
  /** Nom du fichier d'origine, pour l'accessibilité et le suivi. */
  name: string
}

const MAX_SIDE = 1600

/**
 * Allège la photo sur le téléphone avant l'envoi (cahier des charges B.3) :
 * 1 600 px au plus sur le grand côté, WebP qualité 0,82.
 * En cas d'échec (format non pris en charge), la photo d'origine est gardée.
 */
async function compress(file: File): Promise<string> {
  try {
    if (!file.type.startsWith("image/") || file.type === "image/svg+xml") throw new Error("non compressible")
    const bitmap = await createImageBitmap(file)
    const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height))
    const canvas = document.createElement("canvas")
    canvas.width = Math.round(bitmap.width * scale)
    canvas.height = Math.round(bitmap.height * scale)
    canvas.getContext("2d")?.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    bitmap.close()
    const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, "image/webp", 0.82))
    if (!blob) throw new Error("échec")
    return URL.createObjectURL(blob)
  } catch {
    return URL.createObjectURL(file)
  }
}

let seq = 0
const newId = () => `img-${Date.now().toString(36)}-${seq++}`

export interface ImageUploaderProps {
  value: UploadedImage[]
  onChange: (images: UploadedImage[]) => void
  max?: number
  /** Identifiant du champ fichier, pour relier un libellé externe. */
  inputId?: string
}

/**
 * Photos d'un produit : ajout multiple (appareil photo ou galerie), réordonnancement
 * par glisser-déposer ou par menu (accessible au clavier), photo principale, suppression.
 * La première photo est la photo principale, affichée en grand.
 */
export function ImageUploader({ value, onChange, max = 8, inputId = "product-photos" }: ImageUploaderProps) {
  const [busy, setBusy] = React.useState(0)
  const [message, setMessage] = React.useState("")
  const [dragIndex, setDragIndex] = React.useState<number | null>(null)
  const [overIndex, setOverIndex] = React.useState<number | null>(null)
  const remaining = max - value.length

  const add = async (files: FileList | File[]) => {
    const list = Array.from(files).filter((f) => f.type.startsWith("image/"))
    const accepted = list.slice(0, Math.max(0, remaining))
    const refused = list.length - accepted.length
    if (!accepted.length && refused) {
      setMessage(`${max} photos au maximum. Supprimez-en une pour en ajouter une autre.`)
      return
    }
    setBusy((b) => b + accepted.length)
    const added = await Promise.all(accepted.map(async (f) => ({ id: newId(), src: await compress(f), name: f.name })))
    setBusy((b) => b - accepted.length)
    onChange([...value, ...added])
    setMessage(
      `${added.length} photo${added.length > 1 ? "s ajoutées" : " ajoutée"}.` +
        (refused ? ` ${refused} non ajoutée${refused > 1 ? "s" : ""} : ${max} photos au maximum.` : ""),
    )
  }

  const move = (from: number, to: number) => {
    if (to < 0 || to >= value.length || from === to) return
    const next = [...value]
    const [item] = next.splice(from, 1)
    next.splice(to, 0, item!)
    onChange(next)
    setMessage(to === 0 ? "Photo définie comme photo principale." : `Photo déplacée en position ${to + 1}.`)
  }

  const remove = (index: number) => {
    const img = value[index]
    if (img?.src.startsWith("blob:")) URL.revokeObjectURL(img.src)
    onChange(value.filter((_, i) => i !== index))
    setMessage("Photo supprimée.")
  }

  return (
    <div className="flex flex-col gap-3">
      <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4 sm:gap-3" aria-label="Photos du produit">
        {value.map((img, i) => (
          <li
            key={img.id}
            draggable
            onDragStart={(e) => {
              setDragIndex(i)
              e.dataTransfer.effectAllowed = "move"
            }}
            onDragOver={(e) => {
              if (dragIndex === null) return
              e.preventDefault()
              setOverIndex(i)
            }}
            onDragLeave={() => setOverIndex((o) => (o === i ? null : o))}
            onDrop={(e) => {
              e.preventDefault()
              if (dragIndex !== null) move(dragIndex, i)
              setDragIndex(null)
              setOverIndex(null)
            }}
            onDragEnd={() => {
              setDragIndex(null)
              setOverIndex(null)
            }}
            className={cn(
              "group relative aspect-square overflow-hidden rounded-xl bg-muted shadow-[inset_0_0_0_1px_var(--border)] transition-[opacity,box-shadow] duration-150",
              i === 0 && "col-span-2 row-span-2",
              dragIndex === i && "opacity-40",
              overIndex === i && dragIndex !== i && "shadow-[0_0_0_2px_var(--primary)]",
              "cursor-grab active:cursor-grabbing",
            )}
          >
            <img src={img.src} alt={`Photo ${i + 1}${i === 0 ? ", principale" : ""}`} className="size-full object-cover" draggable={false} decoding="async" />
            {i === 0 && (
              <span className="absolute bottom-2 left-2 rounded-full bg-black/60 px-2 py-0.5 text-[11px] font-semibold text-white backdrop-blur-sm">Photo principale</span>
            )}
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <button
                  type="button"
                  aria-label={`Actions pour la photo ${i + 1}`}
                  className="absolute top-1.5 right-1.5 grid size-9 place-items-center rounded-full bg-black/55 text-white backdrop-blur-sm transition-transform active:scale-95 focus-visible:ring-[3px] focus-visible:ring-white/70 focus-visible:outline-none"
                >
                  <HugeiconsIcon icon={MoreHorizontalIcon} strokeWidth={2.2} className="size-4.5" />
                </button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end" className="w-56">
                {i > 0 && (
                  <DropdownMenuItem onSelect={() => move(i, 0)}>
                    <HugeiconsIcon icon={StarIcon} strokeWidth={2} />
                    Définir comme principale
                  </DropdownMenuItem>
                )}
                <DropdownMenuItem disabled={i === 0} onSelect={() => move(i, i - 1)}>
                  <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
                  Déplacer avant
                </DropdownMenuItem>
                <DropdownMenuItem disabled={i === value.length - 1} onSelect={() => move(i, i + 1)}>
                  <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} />
                  Déplacer après
                </DropdownMenuItem>
                <DropdownMenuSeparator />
                <DropdownMenuItem variant="destructive" onSelect={() => remove(i)}>
                  <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                  Supprimer
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          </li>
        ))}

        {Array.from({ length: busy }).map((_, i) => (
          <li key={`busy-${i}`} className="grid aspect-square place-items-center rounded-xl bg-muted" aria-hidden>
            <Spinner className="size-5 text-muted-foreground" />
          </li>
        ))}

        {remaining > 0 && (
          <li className={cn(value.length === 0 && "col-span-3 sm:col-span-4")}>
            <label
              htmlFor={inputId}
              onDragOver={(e) => {
                if (dragIndex === null) e.preventDefault()
              }}
              onDrop={(e) => {
                if (dragIndex !== null) return
                e.preventDefault()
                void add(e.dataTransfer.files)
              }}
              className={cn(
                "flex cursor-pointer flex-col items-center justify-center gap-1.5 rounded-xl border-[1.5px] border-dashed border-input bg-muted/40 text-center transition-colors hover:bg-muted focus-within:ring-[3px] focus-within:ring-ring/50",
                value.length === 0 ? "px-4 py-10" : "aspect-square px-2",
              )}
            >
              <span className="grid size-10 place-items-center rounded-full bg-card shadow-card">
                <HugeiconsIcon icon={ImageAdd01Icon} strokeWidth={1.8} className="size-5 text-primary-ink" />
              </span>
              <span className="text-sm font-medium">{value.length === 0 ? "Prendre ou choisir des photos" : "Ajouter"}</span>
              {value.length === 0 && <span className="text-xs text-muted-foreground">Jusqu’à {max} photos. Elles sont allégées sur votre téléphone avant l’envoi.</span>}
              <input
                id={inputId}
                type="file"
                accept="image/*"
                multiple
                className="sr-only"
                onChange={(e) => {
                  if (e.target.files) void add(e.target.files)
                  e.target.value = ""
                }}
              />
            </label>
          </li>
        )}
      </ul>
      {value.length > 0 && (
        <p className="text-xs text-muted-foreground tabular">
          {value.length} sur {max}. La première photo est la photo principale. Glissez une photo pour la déplacer, ou utilisez son menu.
        </p>
      )}
      <p className="sr-only" role="status" aria-live="polite">
        {message}
      </p>
    </div>
  )
}
