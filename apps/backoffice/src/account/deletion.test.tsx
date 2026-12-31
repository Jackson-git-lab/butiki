import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

type Handler = () => Response

function fakeApi(handlers: Record<string, Handler>) {
  const calls: string[] = []
  const bodies: unknown[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const key = `${request.method} ${new URL(request.url).pathname.replace(/^\/api/, "")}`
      calls.push(key)
      if (key === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      if (key === "POST /auth/deletion/cancel") bodies.push(await request.clone().json())
      const handler = handlers[key]
      return handler ? handler() : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return { calls, bodies }
}

const problem = (status: number, code: string) => Response.json({ status, code }, { status })
const state = (available: boolean, request?: object) => () => Response.json({ available, request })
const pending = (status: string, reasons: string[] = []) => ({
  status,
  reasons,
  requestedAt: "2026-12-28T10:00:00Z",
  executeAt: "2027-01-04T10:00:00Z",
})
const accepted = () => Response.json({ executeAt: "2027-01-04T10:00:00Z" }, { status: 202 })

const open = (path = "/compte") =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)

async function confirmDeletion() {
  await userEvent.click(await screen.findByRole("button", { name: "Supprimer mon compte" }))
  await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Demander la suppression" }))
}

afterEach(() => {
  vi.unstubAllGlobals()
  document.cookie = "XSRF-TOKEN=; max-age=0; path=/"
})

describe("suppression du compte", () => {
  it("désactivée : dit où écrire, sans bouton", async () => {
    fakeApi({ "GET /me/deletion": state(false) })
    open()

    expect(await screen.findByText(/n’est pas encore disponible/)).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Politique de confidentialité et contact" })).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Supprimer mon compte" })).not.toBeInTheDocument()
  })

  it("demande confirmation, enregistre la demande et porte le focus sur son état", async () => {
    const api = fakeApi({ "GET /me/deletion": state(true), "POST /me/deletion": accepted })
    open()

    await confirmDeletion()

    const status = await screen.findByText(/Elle commencera le 4 janvier 2027/)
    await waitFor(() => expect(status).toHaveFocus())
    expect(api.calls).toContain("POST /me/deletion")
    expect(screen.getByRole("button", { name: "Annuler la suppression" })).toBeEnabled()
  })

  it("annule la demande en attente, même désactivée", async () => {
    const api = fakeApi({
      "GET /me/deletion": state(false, pending("REQUESTED")),
      "DELETE /me/deletion": () => new Response(null, { status: 204 }),
    })
    open()

    expect(await screen.findByText(/suspendue/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole("button", { name: "Annuler la suppression" }))

    const status = await screen.findByText(/a été annulée/)
    await waitFor(() => expect(status).toHaveFocus())
    expect(api.calls).toContain("DELETE /me/deletion")
  })

  it.each([
    ["shop-open", "encore ouverte"],
    ["shop-not-purged", "30 jours après sa fermeture"],
    ["orders-in-progress", "commande est encore en cours"],
  ])("explique le motif %s", async (reason, text) => {
    fakeApi({ "GET /me/deletion": state(true, pending("BLOCKED", [reason])) })
    open()

    expect(await screen.findByRole("listitem")).toHaveTextContent(text)
  })

  it("une fois commencée, ne propose plus d'annuler", async () => {
    fakeApi({ "GET /me/deletion": state(true, pending("RUNNING")) })
    open()

    expect(await screen.findByText(/a commencé/)).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Annuler la suppression" })).not.toBeInTheDocument()
  })

  it("redemande le code puis reprend la demande", async () => {
    let confirmed = false
    fakeApi({
      "GET /me/deletion": state(true),
      "POST /me/deletion": () => (confirmed ? accepted() : problem(403, "auth.reauthentication-required")),
      "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"], mfaEnabled: true }),
      "POST /auth/2fa/verify": () => {
        confirmed = true
        return Response.json({ accountId: "a", expiresIn: 900 })
      },
    })
    open()

    await confirmDeletion()
    await userEvent.type(await screen.findByLabelText(/code/i, { selector: "input" }), "123456")
    await userEvent.click(screen.getByRole("button", { name: "Vérifier" }))

    expect(await screen.findByText(/Elle commencera le/)).toBeInTheDocument()
  })

  it("montre l'échec dans la fenêtre et y porte le focus", async () => {
    fakeApi({ "GET /me/deletion": state(true), "POST /me/deletion": () => problem(409, "privacy.platform-role") })
    open()

    await confirmDeletion()

    const alert = await within(screen.getByRole("dialog")).findByRole("alert")
    expect(alert).toHaveTextContent("équipe Butiki")
    await waitFor(() => expect(alert).toHaveFocus())
  })
})

describe("annulation par le lien reçu", () => {
  it("n'annule qu'au geste, avec le jeton du fragment", async () => {
    const api = fakeApi({ "POST /auth/deletion/cancel": () => new Response(null, { status: 204 }) })
    open("/annuler-suppression#jeton-secret")

    const button = await screen.findByRole("button", { name: "Garder mon compte" })
    expect(api.calls).not.toContain("POST /auth/deletion/cancel")
    await userEvent.click(button)

    const done = await screen.findByText(/votre compte est conservé/)
    await waitFor(() => expect(done).toHaveFocus())
    expect(api.bodies).toEqual([{ token: "jeton-secret" }])
  })

  it.each([
    [404, "privacy.unknown-link", "pas reconnu"],
    [409, "privacy.deletion-started", "déjà commencé"],
  ])("explique le refus %s %s", async (status, code, text) => {
    fakeApi({ "POST /auth/deletion/cancel": () => problem(status, code) })
    open("/annuler-suppression#jeton")

    await userEvent.click(await screen.findByRole("button", { name: "Garder mon compte" }))

    const alert = await screen.findByRole("alert")
    expect(alert).toHaveTextContent(text)
    await waitFor(() => expect(alert).toHaveFocus())
  })

  it("signale un lien sans jeton", async () => {
    fakeApi({})
    open("/annuler-suppression")

    expect(await screen.findByRole("alert")).toHaveTextContent("incomplet")
    expect(screen.queryByRole("button", { name: "Garder mon compte" })).not.toBeInTheDocument()
  })
})
