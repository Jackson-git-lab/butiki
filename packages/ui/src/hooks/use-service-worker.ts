import { useCallback, useEffect, useRef, useState } from "react"
import { activateWaitingWorker } from "../lib/pwa"

/**
 * Enregistre le service worker et signale quand une nouvelle version attend. La page n'est rechargée que sur
 * demande de la personne (`update`), jamais d'elle-même : un formulaire en cours ne doit pas être perdu.
 */
export function useServiceWorker(url: string, enabled: boolean) {
  const [waiting, setWaiting] = useState<ServiceWorkerRegistration | null>(null)
  const requested = useRef(false)

  useEffect(() => {
    if (!enabled || !("serviceWorker" in navigator)) return
    // À la première visite aussi, le service worker prend la main (clients.claim) : sans demande, on ne recharge pas.
    const onControllerChange = () => {
      if (!requested.current) return
      requested.current = false
      window.location.reload()
    }
    const watch = (registration: ServiceWorkerRegistration) => {
      const check = () => registration.waiting && navigator.serviceWorker.controller && setWaiting(registration)
      check()
      registration.addEventListener("updatefound", () => {
        registration.installing?.addEventListener("statechange", check)
      })
    }
    navigator.serviceWorker.addEventListener("controllerchange", onControllerChange)
    navigator.serviceWorker
      .register(url, { scope: "/" })
      .then(watch)
      .catch(() => {
        // Sans service worker, tout fonctionne comme avant : pas de message pour la personne.
      })
    return () => navigator.serviceWorker.removeEventListener("controllerchange", onControllerChange)
  }, [url, enabled])

  const update = useCallback(() => {
    if (!waiting) return
    // Mise à jour déjà activée depuis un autre onglet : plus rien n'attend, il reste à recharger celui-ci.
    if (!waiting.waiting) return window.location.reload()
    requested.current = true
    activateWaitingWorker(waiting)
  }, [waiting])

  return { updateReady: waiting !== null, update }
}
