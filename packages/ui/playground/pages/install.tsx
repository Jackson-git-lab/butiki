import { useEffect, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Cancel01Icon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"

type InstallEvent = Event & { prompt: () => Promise<void> }
let deferred: InstallEvent | null = null
if (typeof window !== "undefined") {
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault()
    deferred = e as InstallEvent
  })
}

/** Invitation à installer l'espace commerçant comme une application (icône, plein écran, raccourcis). */
export function InstallAppCard() {
  const [hidden, setHidden] = useState(() => {
    try {
      return localStorage.getItem("butiki-install-hidden") === "1" || window.matchMedia("(display-mode: standalone)").matches
    } catch {
      return false
    }
  })
  const [, force] = useState(0)
  useEffect(() => {
    const on = () => force((n) => n + 1)
    window.addEventListener("beforeinstallprompt", on)
    return () => window.removeEventListener("beforeinstallprompt", on)
  }, [])
  if (hidden) return null
  const hide = () => {
    setHidden(true)
    try {
      localStorage.setItem("butiki-install-hidden", "1")
    } catch {
      /* stockage indisponible */
    }
  }
  return (
    <section aria-labelledby="install-title" className="relative flex items-center gap-4 overflow-hidden rounded-2xl bg-card p-4 pr-12 shadow-card">
      <img src="/icon-192.png" alt="" width={56} height={56} className="size-14 shrink-0 rounded-[14px] shadow-sm" />
      <div className="flex min-w-0 flex-1 flex-col gap-0.5">
        <h2 id="install-title" className="text-sm font-semibold">Butiki sur votre écran d’accueil</h2>
        <p className="text-[13px] text-pretty text-muted-foreground">Ouvrez votre boutique en un toucher, comme une application. Rien à télécharger depuis un magasin d’applications.</p>
      </div>
      <Button
        size="sm"
        onClick={async () => {
          if (deferred) {
            await deferred.prompt()
            deferred = null
            hide()
          } else {
            toast("Installer Butiki", {
              description: "Android : menu ⋮ du navigateur, puis « Installer l’application ». iPhone : bouton Partager, puis « Sur l’écran d’accueil ».",
            })
          }
        }}
      >
        Installer
      </Button>
      <button type="button" onClick={hide} aria-label="Masquer" className="absolute top-2 right-2 grid size-9 place-items-center rounded-full text-muted-foreground hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
        <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-4" />
      </button>
    </section>
  )
}
