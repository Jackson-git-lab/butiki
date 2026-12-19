"use client"

import { useState } from "react"
import { useInstallPrompt } from "../hooks/use-install-prompt"
import { useOnline } from "../hooks/use-online"
import { useServiceWorker } from "../hooks/use-service-worker"

export interface InstallLabels {
  region: string
  title: string
  description: string
  install: string
  dismiss: string
  iosTitle: string
  iosSteps: string
}

export interface UpdateLabels {
  message: string
  reload: string
  dismiss: string
}

const card =
  "pointer-events-auto flex w-full max-w-md flex-wrap items-center gap-3 rounded-xl border border-border bg-card p-3 text-sm text-foreground shadow-lg"
const primaryButton =
  "inline-flex h-9 items-center rounded-full border border-foreground px-4 font-medium hover:bg-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-foreground"
const quietButton =
  "inline-flex h-9 items-center rounded-full px-3 text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-foreground"

/** Bannière discrète « Installer l'application » ; sur iOS Safari, les étapes du menu Partager à la place. */
export function InstallBanner({ labels }: { labels: InstallLabels }) {
  const { mode, install, dismiss } = useInstallPrompt()
  if (!mode) return null
  return (
    <section aria-label={labels.region} className="pointer-events-none fixed inset-x-0 bottom-0 z-40 flex p-3 sm:justify-end">
      <div className={card}>
        <div className="min-w-0 flex-1">
          <p className="font-semibold">{mode === "ios" ? labels.iosTitle : labels.title}</p>
          <p className="text-muted-foreground">{mode === "ios" ? labels.iosSteps : labels.description}</p>
        </div>
        {mode === "native" && (
          <button type="button" className={primaryButton} onClick={() => void install()}>
            {labels.install}
          </button>
        )}
        <button type="button" className={quietButton} onClick={dismiss}>
          {labels.dismiss}
        </button>
      </div>
    </section>
  )
}

/** Enregistre le service worker et affiche, sans bloquer la page, qu'une nouvelle version est disponible. */
export function UpdateNotice({ labels, workerUrl = "/sw.js", enabled }: { labels: UpdateLabels; workerUrl?: string; enabled: boolean }) {
  const { updateReady, update } = useServiceWorker(workerUrl, enabled)
  const [hidden, setHidden] = useState(false)
  return (
    <div role="status" aria-live="polite" className="pointer-events-none fixed inset-x-0 top-0 z-40 flex justify-center p-3">
      {updateReady && !hidden && (
        <div className={card}>
          <p className="min-w-0 flex-1">{labels.message}</p>
          <button type="button" className={primaryButton} onClick={update}>
            {labels.reload}
          </button>
          <button type="button" className={quietButton} onClick={() => setHidden(true)}>
            {labels.dismiss}
          </button>
        </div>
      )}
    </div>
  )
}

/** Bandeau « hors connexion » : annoncé aux lecteurs d'écran, sans voler le focus. */
export function OfflineNotice({ message }: { message: string }) {
  const online = useOnline()
  return (
    <div role="status" aria-live="polite">
      {!online && <p className="bg-muted px-4 py-2 text-center text-sm text-foreground">{message}</p>}
    </div>
  )
}
