import { HugeiconsIcon } from "@hugeicons/react"
import { Image01Icon, InformationCircleIcon } from "@hugeicons/core-free-icons"

/** Rappel visible : le prototype n'affiche que des données inventées pour la démonstration. */
export function ExampleNotice() {
  return (
    <p className="flex items-center gap-2 self-start rounded-full bg-info-soft px-3 py-1 text-xs font-medium text-info">
      <HugeiconsIcon icon={InformationCircleIcon} strokeWidth={2} className="size-3.5" />
      Prototype : données d’exemple
    </p>
  )
}

/** Vignette produit : la photo principale, ou un emplacement neutre s'il n'y en a pas. */
export function Thumb({ src, className = "size-10" }: { src?: string; className?: string }) {
  if (src)
    return (
      <img
        src={src}
        alt=""
        loading="lazy"
        decoding="async"
        width={96}
        height={96}
        className={`${className} shrink-0 rounded-lg object-cover shadow-[inset_0_0_0_1px_var(--border)]`}
      />
    )
  return (
    <span aria-hidden className={`${className} grid shrink-0 place-items-center rounded-lg bg-muted text-muted-foreground shadow-[inset_0_0_0_1px_var(--border)]`}>
      <HugeiconsIcon icon={Image01Icon} strokeWidth={1.6} className="size-5" />
    </span>
  )
}
