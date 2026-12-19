import { useCallback, useEffect, useState } from "react"
import {
  isIosSafari,
  isStandalone,
  rememberDismissal,
  wasDismissed,
  type InstallMode,
  type InstallPromptEvent,
} from "../lib/pwa"

/**
 * Propose l'installation : l'invite native quand le navigateur la fournit (beforeinstallprompt), sinon les
 * instructions pour Safari sur iOS. Rien si l'application est déjà installée ou si la proposition a été refusée.
 */
export function useInstallPrompt() {
  const [mode, setMode] = useState<InstallMode>(null)
  const [event, setEvent] = useState<InstallPromptEvent | null>(null)

  useEffect(() => {
    if (isStandalone() || wasDismissed(localStorage)) return
    if (isIosSafari(navigator.userAgent, navigator.maxTouchPoints)) setMode("ios")
    const onPrompt = (e: Event) => {
      e.preventDefault()
      setEvent(e as InstallPromptEvent)
      setMode("native")
    }
    const onInstalled = () => {
      setEvent(null)
      setMode(null)
    }
    window.addEventListener("beforeinstallprompt", onPrompt)
    window.addEventListener("appinstalled", onInstalled)
    return () => {
      window.removeEventListener("beforeinstallprompt", onPrompt)
      window.removeEventListener("appinstalled", onInstalled)
    }
  }, [])

  const dismiss = useCallback(() => {
    rememberDismissal(localStorage)
    setMode(null)
  }, [])

  const install = useCallback(async () => {
    if (!event) return
    await event.prompt()
    const { outcome } = await event.userChoice
    // Le même événement ne sert qu'une fois.
    setEvent(null)
    if (outcome === "dismissed") rememberDismissal(localStorage)
    setMode(null)
  }, [event])

  return { mode, install, dismiss }
}
