"use client"

import { InstallBanner, UpdateNotice, type InstallLabels, type UpdateLabels } from "@butiki/ui/components/pwa-prompts"

/** Installation de la boutique et mise à jour du service worker ; textes traduits côté serveur. */
export function PwaClient({
  install,
  update,
  enabled,
}: {
  install: InstallLabels
  update: UpdateLabels
  enabled: boolean
}) {
  return (
    <>
      <UpdateNotice labels={update} enabled={enabled} />
      <InstallBanner labels={install} />
    </>
  )
}

/** Bouton de la page hors ligne : recharge la page demandée. */
export function RetryButton({ children }: { children: string }) {
  return (
    <button
      type="button"
      onClick={() => window.location.reload()}
      className="inline-flex h-11 items-center rounded-full border border-foreground px-6 font-medium hover:bg-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-foreground"
    >
      {children}
    </button>
  )
}
