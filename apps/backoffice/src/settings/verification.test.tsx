import { render, screen } from "@testing-library/react"
import { MemoryRouter } from "react-router"
import { beforeEach, describe, expect, it, vi } from "vitest"
import { VerificationCard } from "./verification-card"

const commerce = vi.hoisted(() => ({ GET: vi.fn() }))
const payments = vi.hoisted(() => ({ GET: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce, payments } }))

const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderCard(state: string, identityVerified = false, account = "KYC_PENDING") {
  commerce.GET.mockResolvedValue(ok({ state, identityVerified }))
  payments.GET.mockResolvedValue(ok({ status: account }))
  render(
    <MemoryRouter>
      <VerificationCard shop={{ id: "s1" }} />
    </MemoryRouter>,
  )
}

beforeEach(() => {
  commerce.GET.mockReset()
  payments.GET.mockReset()
})

describe("paramètres : vérification du vendeur", () => {
  it("annonce le badge d'un vendeur vérifié", async () => {
    renderCard("VERIFIED", true)
    expect(await screen.findByText("Vérifiée")).toBeInTheDocument()
    expect(screen.getByText(/affiche «\sIdentité du vendeur vérifiée\s»/)).toBeInTheDocument()
    expect(payments.GET).not.toHaveBeenCalled()
  })

  it("demande les informations légales quand le badge n'a pas de nom à couvrir", async () => {
    renderCard("VERIFIED", false)
    expect(
      await screen.findByText(/Complétez les informations légales\. Le badge apparaîtra quand l’équipe/),
    ).toBeInTheDocument()
  })

  it("montre un refus de Jèko, connu du compte de paiement", async () => {
    renderCard("PENDING", false, "KYC_FAILED")
    expect(await screen.findByText("Refusée")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Voir les paiements" })).toHaveAttribute("href", "/paiements")
  })

  it("signale un état indisponible", async () => {
    commerce.GET.mockRejectedValue(new TypeError("réseau"))
    render(
      <MemoryRouter>
        <VerificationCard shop={{ id: "s1" }} />
      </MemoryRouter>,
    )
    expect(await screen.findByRole("alert")).toHaveTextContent("indisponible")
  })
})
