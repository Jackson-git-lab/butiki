import * as React from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ComputerIcon, Moon02Icon, Sun03Icon } from "@hugeicons/core-free-icons"

import { Button } from "./ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuTrigger,
} from "./ui/dropdown-menu"

export type ThemeChoice = "system" | "light" | "dark"
const KEY = "butiki-theme"

function readChoice(): ThemeChoice {
  try {
    const v = localStorage.getItem(KEY)
    return v === "light" || v === "dark" ? v : "system"
  } catch {
    return "system"
  }
}

function isDark(choice: ThemeChoice) {
  return choice === "dark" || (choice === "system" && window.matchMedia("(prefers-color-scheme: dark)").matches)
}

/** Applique le thème sur <html> (classe .dark) et le retient sur cet appareil. */
export function useTheme() {
  const [choice, setChoice] = React.useState<ThemeChoice>(readChoice)
  const [dark, setDark] = React.useState(() => isDark(readChoice()))
  const first = React.useRef(true)

  React.useEffect(() => {
    const mq = window.matchMedia("(prefers-color-scheme: dark)")
    const set = () => {
      const d = isDark(choice)
      document.documentElement.classList.toggle("dark", d)
      document.documentElement.style.colorScheme = d ? "dark" : "light"
      setDark(d)
    }
    // Passage clair ↔ sombre en fondu enchaîné (pas de saut brutal de luminosité), sauf au chargement.
    const apply = () => {
      type VT = { ready: Promise<void>; finished: Promise<void>; updateCallbackDone: Promise<void> }
      const doc = document as Document & { startViewTransition?: (cb: () => void) => VT }
      const calm = window.matchMedia("(prefers-reduced-motion: reduce)").matches
      if (!first.current && doc.startViewTransition && !calm) {
        const vt = doc.startViewTransition(set)
        // Une transition interrompue par une autre n'est pas une erreur.
        for (const p of [vt.ready, vt.finished, vt.updateCallbackDone]) p.catch(() => {})
      } else set()
    }
    apply()
    first.current = false
    try {
      if (choice === "system") localStorage.removeItem(KEY)
      else localStorage.setItem(KEY, choice)
    } catch {
      /* stockage indisponible (navigation privée) : le choix vaut pour la session */
    }
    mq.addEventListener("change", apply)
    return () => mq.removeEventListener("change", apply)
  }, [choice])

  return { choice, setChoice, dark }
}

const LABELS = {
  button: "Apparence : clair ou sombre",
  title: "Apparence",
  system: "Automatique",
  light: "Clair",
  dark: "Sombre",
}

/** Bouton de la barre du haut : Automatique, Clair ou Sombre. Français par défaut. */
export function ThemeToggle({ labels = LABELS }: { labels?: typeof LABELS }) {
  const { choice, setChoice, dark } = useTheme()
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" aria-label={labels.button} className="size-10 rounded-full">
          <HugeiconsIcon icon={dark ? Moon02Icon : Sun03Icon} strokeWidth={1.8} className="size-5" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-48">
        <DropdownMenuLabel className="text-xs text-muted-foreground">{labels.title}</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={choice} onValueChange={(v) => setChoice(v as ThemeChoice)}>
          <DropdownMenuRadioItem value="system">
            <HugeiconsIcon icon={ComputerIcon} strokeWidth={1.8} />
            {labels.system}
          </DropdownMenuRadioItem>
          <DropdownMenuRadioItem value="light">
            <HugeiconsIcon icon={Sun03Icon} strokeWidth={1.8} />
            {labels.light}
          </DropdownMenuRadioItem>
          <DropdownMenuRadioItem value="dark">
            <HugeiconsIcon icon={Moon02Icon} strokeWidth={1.8} />
            {labels.dark}
          </DropdownMenuRadioItem>
        </DropdownMenuRadioGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
