import { cn } from "@butiki/ui/lib/utils"
import { useId, useState, type ReactNode } from "react"

/**
 * Contenu d'en-tête replié derrière un bouton sur petit écran. À partir de « lg », le bouton disparaît et les enfants
 * se placent directement dans l'en-tête.
 */
export function HeaderMenu({ label, children }: { label: string; children: ReactNode }) {
  const [open, setOpen] = useState(false)
  const id = useId()
  return (
    <>
      <button
        type="button"
        aria-expanded={open}
        aria-controls={id}
        onClick={() => setOpen((value) => !value)}
        className="ml-auto inline-flex min-h-11 items-center rounded-lg border border-border px-4 text-sm font-medium lg:hidden"
      >
        {label}
      </button>
      <div
        id={id}
        // Le menu se referme dès qu'une page est choisie.
        onClick={(event) => (event.target as Element).closest("a") && setOpen(false)}
        onKeyDown={(event) => event.key === "Escape" && setOpen(false)}
        className={cn(open ? "flex" : "hidden", "w-full flex-col gap-2 pb-2 lg:contents")}
      >
        {children}
      </div>
    </>
  )
}
