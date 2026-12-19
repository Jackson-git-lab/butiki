/** Logique commune de l'installation et du service worker, sans dépendance à React (testable seule). */

/** Événement non standard de Chromium, déclenché quand le navigateur propose d'installer l'application. */
export interface InstallPromptEvent extends Event {
  prompt(): Promise<void>
  userChoice: Promise<{ outcome: "accepted" | "dismissed" }>
}

export type InstallMode = "native" | "ios" | null

const DISMISSED_KEY = "butiki.installation.refusee"
/** Après un refus, on ne repropose pas l'installation avant 30 jours. */
export const DISMISS_DAYS = 30

/** Safari sur iPhone et iPad (y compris iPadOS qui se présente comme un Mac) : pas de beforeinstallprompt. */
export function isIosSafari(userAgent: string, maxTouchPoints = 0): boolean {
  const ios = /iPhone|iPad|iPod/.test(userAgent) || (/Macintosh/.test(userAgent) && maxTouchPoints > 1)
  // Chrome, Firefox, Edge et Opera sur iOS sont des habillages de WebKit sans menu « Sur l'écran d'accueil ».
  return ios && /Safari/.test(userAgent) && !/CriOS|FxiOS|EdgiOS|OPiOS/.test(userAgent)
}

export function isStandalone(): boolean {
  if (typeof window === "undefined") return false
  const ios = (navigator as Navigator & { standalone?: boolean }).standalone === true
  return ios || window.matchMedia?.("(display-mode: standalone)").matches === true
}

export function wasDismissed(storage: Pick<Storage, "getItem">, now = Date.now()): boolean {
  const at = Number(storage.getItem(DISMISSED_KEY))
  return Number.isFinite(at) && at > 0 && now - at < DISMISS_DAYS * 86_400_000
}

export function rememberDismissal(storage: Pick<Storage, "setItem">, now = Date.now()) {
  storage.setItem(DISMISSED_KEY, String(now))
}

/** Demande au service worker en attente de prendre la main (message géré par les sw.js des applications). */
export function activateWaitingWorker(registration: Pick<ServiceWorkerRegistration, "waiting">) {
  registration.waiting?.postMessage({ type: "SKIP_WAITING" })
}
