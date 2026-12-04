import * as React from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowLeft01Icon, ArrowRight01Icon, Cancel01Icon, ZoomInAreaIcon } from "@hugeicons/core-free-icons"
import { Dialog as DialogPrimitive } from "radix-ui"

import { cn } from "../lib/utils"

export interface GalleryImage {
  src: string
  alt: string
}

const reduceMotion = () => typeof window !== "undefined" && window.matchMedia("(prefers-reduced-motion: reduce)").matches

/** Piste défilante à aimantation : un geste de glisser = une photo, comme sur iOS. */
function useTrack(count: number) {
  const ref = React.useRef<HTMLDivElement>(null)
  const [index, setIndex] = React.useState(0)
  const onScroll = React.useCallback(() => {
    const el = ref.current
    if (!el || !el.clientWidth) return
    setIndex(Math.max(0, Math.min(count - 1, Math.round(el.scrollLeft / el.clientWidth))))
  }, [count])
  const go = React.useCallback(
    (i: number, instant = false) => {
      const el = ref.current
      if (!el) return
      const target = Math.max(0, Math.min(count - 1, i))
      el.scrollTo({ left: target * el.clientWidth, behavior: instant || reduceMotion() ? "auto" : "smooth" })
      setIndex(target)
    },
    [count],
  )
  return { ref, index, onScroll, go }
}

function Arrow({ dir, onClick, disabled, className }: { dir: "prev" | "next"; onClick: () => void; disabled: boolean; className?: string }) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      aria-label={dir === "prev" ? "Photo précédente" : "Photo suivante"}
      className={cn(
        "absolute top-1/2 grid size-10 -translate-y-1/2 place-items-center rounded-full bg-white/85 text-[#1d1d1f] shadow-pop backdrop-blur-md transition-[opacity,transform] duration-150 active:scale-95 disabled:pointer-events-none disabled:opacity-0 focus-visible:ring-[3px] focus-visible:ring-ring/60 focus-visible:outline-none",
        dir === "prev" ? "left-3" : "right-3",
        className,
      )}
    >
      <HugeiconsIcon icon={dir === "prev" ? ArrowLeft01Icon : ArrowRight01Icon} strokeWidth={2.2} className="size-5" />
    </button>
  )
}

/**
 * Galerie de la page produit (côté client).
 * - Mobile : on fait glisser les photos d'un doigt ; un compteur indique la position.
 * - Ordinateur : flèches au survol, miniatures cliquables, flèches du clavier.
 * - Un appui sur la photo l'ouvre en plein écran, sur fond noir, sans recadrage.
 */
export function ProductGallery({ images, className }: { images: GalleryImage[]; className?: string }) {
  const count = images.length
  const main = useTrack(count)
  const [viewer, setViewer] = React.useState<number | null>(null)

  const onKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "ArrowRight") {
      e.preventDefault()
      main.go(main.index + 1)
    } else if (e.key === "ArrowLeft") {
      e.preventDefault()
      main.go(main.index - 1)
    }
  }

  if (count === 0) return null

  return (
    <div className={cn("flex flex-col gap-3", className)}>
      <div className="group relative overflow-hidden bg-muted md:rounded-2xl" role="region" aria-roledescription="galerie" aria-label="Photos du produit">
        <div
          ref={main.ref}
          onScroll={main.onScroll}
          onKeyDown={onKeyDown}
          tabIndex={0}
          aria-label={`Photo ${main.index + 1} sur ${count}. Flèches gauche et droite pour changer.`}
          className="flex snap-x snap-mandatory overflow-x-auto overscroll-x-contain [scrollbar-width:none] focus-visible:ring-[3px] focus-visible:ring-ring/60 focus-visible:outline-none focus-visible:ring-inset [&::-webkit-scrollbar]:hidden"
        >
          {images.map((img, i) => (
            <button
              key={img.src + i}
              type="button"
              onClick={() => setViewer(i)}
              tabIndex={-1}
              aria-label={`Agrandir la photo ${i + 1}\u00a0: ${img.alt}`}
              className="relative aspect-square w-full shrink-0 snap-center snap-always cursor-zoom-in"
            >
              <img
                src={img.src}
                alt={img.alt}
                className="size-full object-cover"
                loading={i === 0 ? "eager" : "lazy"}
                fetchPriority={i === 0 ? "high" : "auto"}
                decoding="async"
                width={800}
                height={800}
                draggable={false}
              />
            </button>
          ))}
        </div>

        {count > 1 && (
          <>
            <Arrow dir="prev" onClick={() => main.go(main.index - 1)} disabled={main.index === 0} className="hidden opacity-0 group-hover:opacity-100 focus-visible:opacity-100 md:grid" />
            <Arrow dir="next" onClick={() => main.go(main.index + 1)} disabled={main.index === count - 1} className="hidden opacity-0 group-hover:opacity-100 focus-visible:opacity-100 md:grid" />
            <span className="pointer-events-none absolute right-3 bottom-3 rounded-full bg-black/55 px-2.5 py-1 text-xs font-semibold text-white backdrop-blur-sm tabular" aria-hidden>
              {main.index + 1} / {count}
            </span>
            {/* Points de position, utiles sur mobile où les miniatures sont masquées. */}
            <span className="pointer-events-none absolute bottom-3.5 left-1/2 flex -translate-x-1/2 gap-1.5 md:hidden" aria-hidden>
              {images.map((_, i) => (
                <span key={i} className={cn("size-1.5 rounded-full transition-[background-color,width] duration-200", i === main.index ? "w-4 bg-white" : "bg-white/55")} />
              ))}
            </span>
          </>
        )}
        <span className="pointer-events-none absolute top-3 right-3 grid size-8 place-items-center rounded-full bg-black/45 text-white opacity-0 backdrop-blur-sm transition-opacity group-hover:opacity-100" aria-hidden>
          <HugeiconsIcon icon={ZoomInAreaIcon} strokeWidth={2} className="size-4" />
        </span>
      </div>

      {count > 1 && (
        <div className="hidden gap-2 px-0 md:flex" role="group" aria-label="Choisir une photo">
          {images.map((img, i) => (
            <button
              key={img.src + i}
              type="button"
              onClick={() => main.go(i)}
              aria-label={`Afficher la photo ${i + 1}`}
              aria-current={i === main.index ? "true" : undefined}
              className={cn(
                "size-16 overflow-hidden rounded-lg bg-muted transition-[box-shadow,opacity] duration-150 focus-visible:ring-[3px] focus-visible:ring-ring/60 focus-visible:outline-none",
                i === main.index ? "shadow-[0_0_0_2px_var(--foreground)]" : "opacity-70 hover:opacity-100",
              )}
            >
              <img src={img.src} alt="" className="size-full object-cover" loading="lazy" decoding="async" width={64} height={64} />
            </button>
          ))}
        </div>
      )}

      {viewer !== null && (
        <FullscreenViewer
          images={images}
          start={viewer}
          onClose={(last) => {
            setViewer(null)
            main.go(last, true)
            // Rendre le focus à la galerie : le bouton d'ouverture n'est pas atteignable au clavier.
            requestAnimationFrame(() => main.ref.current?.focus({ preventScroll: true }))
          }}
        />
      )}
    </div>
  )
}

function FullscreenViewer({ images, start, onClose }: { images: GalleryImage[]; start: number; onClose: (index: number) => void }) {
  const count = images.length
  const t = useTrack(count)
  React.useLayoutEffect(() => {
    // Se placer directement sur la photo touchée, sans animation.
    requestAnimationFrame(() => t.go(start, true))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  return (
    <DialogPrimitive.Root open onOpenChange={(o) => !o && onClose(t.index)}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="fixed inset-0 z-50 bg-black data-[state=open]:animate-in data-[state=open]:fade-in-0" />
        <DialogPrimitive.Content
          className="fixed inset-0 z-50 flex flex-col text-white outline-none data-[state=open]:animate-in data-[state=open]:fade-in-0"
          onKeyDown={(e) => {
            if (e.key === "ArrowRight") t.go(t.index + 1)
            if (e.key === "ArrowLeft") t.go(t.index - 1)
          }}
        >
          <DialogPrimitive.Title className="sr-only">Photos du produit</DialogPrimitive.Title>
          <DialogPrimitive.Description className="sr-only">
            Photo {t.index + 1} sur {count}. Flèches gauche et droite pour changer, Échap pour fermer.
          </DialogPrimitive.Description>
          <div className="flex items-center justify-between px-4 pt-[max(env(safe-area-inset-top),0.75rem)] pb-2">
            <span className="text-sm font-semibold tabular" aria-hidden>
              {t.index + 1} / {count}
            </span>
            <DialogPrimitive.Close
              aria-label="Fermer"
              className="grid size-11 place-items-center rounded-full bg-white/15 transition-transform active:scale-95 focus-visible:ring-[3px] focus-visible:ring-white/70 focus-visible:outline-none"
            >
              <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-5" />
            </DialogPrimitive.Close>
          </div>
          <div className="relative min-h-0 flex-1">
            <div
              ref={t.ref}
              onScroll={t.onScroll}
              className="flex h-full snap-x snap-mandatory overflow-x-auto overscroll-contain [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
            >
              {images.map((img, i) => (
                <div key={img.src + i} className="grid h-full w-full shrink-0 snap-center snap-always place-items-center p-2 [touch-action:pan-x_pinch-zoom]">
                  <img src={img.src} alt={img.alt} className="max-h-full max-w-full object-contain" decoding="async" draggable={false} />
                </div>
              ))}
            </div>
            {count > 1 && (
              <>
                <Arrow dir="prev" onClick={() => t.go(t.index - 1)} disabled={t.index === 0} className="hidden md:grid" />
                <Arrow dir="next" onClick={() => t.go(t.index + 1)} disabled={t.index === count - 1} className="hidden md:grid" />
              </>
            )}
          </div>
          <p className="px-4 pt-2 pb-[max(env(safe-area-inset-bottom),1rem)] text-center text-sm text-white/80">{images[t.index]?.alt}</p>
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  )
}
