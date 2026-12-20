import { InstallBanner, OfflineNotice } from "@butiki/ui/components/pwa-prompts"
import { act, render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"

const labels = {
  region: "Installer l'application",
  title: "Installer l'application",
  description: "Ajoutez-la à votre écran d'accueil.",
  install: "Installer",
  dismiss: "Plus tard",
  iosTitle: "Installer sur iPhone",
  iosSteps: "Touchez Partager puis Sur l'écran d'accueil.",
}

function promptEvent(outcome: "accepted" | "dismissed" = "accepted") {
  const event = new Event("beforeinstallprompt", { cancelable: true }) as Event & {
    prompt: () => Promise<void>
    userChoice: Promise<{ outcome: string }>
  }
  event.prompt = vi.fn(async () => {})
  event.userChoice = Promise.resolve({ outcome })
  return event
}

describe("InstallBanner", () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it("ne montre rien tant que le navigateur ne propose pas l'installation", () => {
    render(<InstallBanner labels={labels} />)
    expect(screen.queryByRole("region")).toBeNull()
  })

  it("propose l'invite native et l'utilise au clic", async () => {
    render(<InstallBanner labels={labels} />)
    const event = promptEvent()
    act(() => void window.dispatchEvent(event))
    expect(event.defaultPrevented).toBe(true)
    await userEvent.click(screen.getByRole("button", { name: "Installer" }))
    expect(event.prompt).toHaveBeenCalledOnce()
    expect(screen.queryByRole("region")).toBeNull()
  })

  it("est accessible : région nommée, boutons atteignables au clavier", async () => {
    render(<InstallBanner labels={labels} />)
    act(() => void window.dispatchEvent(promptEvent()))
    expect(screen.getByRole("region", { name: "Installer l'application" })).toBeInTheDocument()
    await userEvent.tab()
    expect(screen.getByRole("button", { name: "Installer" })).toHaveFocus()
    await userEvent.keyboard("{Enter}")
    expect(screen.queryByRole("region")).toBeNull()
  })

  it("mémorise le refus et ne reproposera pas tout de suite", async () => {
    const first = render(<InstallBanner labels={labels} />)
    act(() => void window.dispatchEvent(promptEvent()))
    await userEvent.click(screen.getByRole("button", { name: "Plus tard" }))
    first.unmount()
    render(<InstallBanner labels={labels} />)
    act(() => void window.dispatchEvent(promptEvent()))
    expect(screen.queryByRole("region")).toBeNull()
  })

  it("explique le menu Partager sur Safari iOS, sans bouton d'installation", () => {
    vi.spyOn(navigator, "userAgent", "get").mockReturnValue(
      "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Version/17.0 Mobile/15E148 Safari/604.1",
    )
    render(<InstallBanner labels={labels} />)
    expect(screen.getByText("Installer sur iPhone")).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Installer" })).toBeNull()
  })

  it("ne propose rien quand l'application est déjà installée", () => {
    vi.stubGlobal("matchMedia", () => ({ matches: true }))
    render(<InstallBanner labels={labels} />)
    act(() => void window.dispatchEvent(promptEvent()))
    expect(screen.queryByRole("region")).toBeNull()
  })
})

describe("OfflineNotice", () => {
  afterEach(() => vi.restoreAllMocks())

  it("annonce la lecture seule dès que la connexion tombe, puis disparaît", () => {
    render(<OfflineNotice message="Hors connexion" />)
    expect(screen.queryByText("Hors connexion")).toBeNull()
    vi.spyOn(navigator, "onLine", "get").mockReturnValue(false)
    act(() => void window.dispatchEvent(new Event("offline")))
    expect(screen.getByText("Hors connexion")).toBeInTheDocument()
    vi.spyOn(navigator, "onLine", "get").mockReturnValue(true)
    act(() => void window.dispatchEvent(new Event("online")))
    expect(screen.queryByText("Hors connexion")).toBeNull()
  })
})
