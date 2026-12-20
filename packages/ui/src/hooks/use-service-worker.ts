import { useCallback, useEffect, useState } from "react"
import { activateWaitingWorker } from "../lib/pwa"

/**
 * Enregistre le service worker et signale quand une nouvelle version attend. La page n'est rechargée que sur
 * demande de la personne (`update`), jamais d'elle-même : un formulaire en cours ne doit pas être perdu.
 */
export function useServiceWorker(url: string, enabled: boolean) {
  const [waiting, setWaiting] = useState<ServiceWorkerRegistration | null>(null)

  useEffect(() => {
    if (!enabled || !("serviceWorker" in navigator)) return
    let reloading = false
    const onControllerChange = () => {
      if (reloading) return
      reloading = true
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
    if (waiting) activateWaitingWorker(waiting)
  }, [waiting])

  return { updateReady: waiting !== null, update }
}
