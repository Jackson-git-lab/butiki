import { configure, render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

type Handler = () => Response

function fakeApi(handlers: Record<string, Handler>) {
  const calls: string[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const key = `${request.method} ${new URL(request.url).pathname.replace(/^\/api/, "")}`
      calls.push(key)
      if (key === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      const handler = handlers[key]
      return handler ? handler() : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return { exports: () => calls.filter((call) => call.endsWith("/export")) }
}

const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json({ status, code, ...extra }, { status })

const accountPart = () => Response.json({ exportedAt: "2026-12-28T10:00:00Z", account: { email: "awa@exemple.ci" } })

const parts: Record<string, Handler> = {
  "GET /me/export": accountPart,
  "GET /orders/mine/export": () => Response.json({ orders: [] }),
  "GET /payments/mine/export": () => Response.json({ accounts: [] }),
}

function captureDownloads() {
  const files: { name: string; blob: Blob }[] = []
  let blob: Blob
  URL.createObjectURL = vi.fn((value) => {
    blob = value as Blob
    return "blob:export"
  })
  URL.revokeObjectURL = vi.fn()
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (this: HTMLAnchorElement) {
    files.push({ name: this.download, blob })
  })
  return files
}

const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/compte"] })} />)
const download = async () => userEvent.click(await screen.findByRole("button", { name: "Télécharger" }))

configure({ asyncUtilTimeout: 60_000 })

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe("compte et données", () => {
  it("assemble les trois parts dans un seul fichier", async () => {
    const api = fakeApi(parts)
    const files = captureDownloads()
    open()
    await download()

    await waitFor(() => expect(files).toHaveLength(1))
    expect(files[0]!.name).toBe("butiki-data-2026-12-28.json")
    const content = JSON.parse(await files[0]!.blob.text())
    expect(content.account.account.email).toBe("awa@exemple.ci")
    expect(content.commerce).toEqual({ orders: [] })
    expect(content.payments).toEqual({ accounts: [] })
    expect(api.exports()).toEqual(["GET /me/export", "GET /orders/mine/export", "GET /payments/mine/export"])
    expect(screen.getByRole("status")).toHaveTextContent("Le fichier a été téléchargé.")
  })

  it("ne produit pas de fichier incomplet et place le focus sur l'erreur", async () => {
    fakeApi({ ...parts, "GET /payments/mine/export": () => problem(503, "privacy.unavailable") })
    const files = captureDownloads()
    open()
    await download()

    const alert = await screen.findByRole("alert")
    expect(alert).toHaveTextContent("Le serveur ne répond pas")
    await waitFor(() => expect(alert).toHaveFocus())
    expect(files).toEqual([])
  })

  it("dit quand réessayer après la limite quotidienne", async () => {
    fakeApi({ "GET /me/export": () => problem(429, "privacy.export-limit", { retryAfterSeconds: 7000 }) })
    open()
    await download()

    expect(await screen.findByRole("alert")).toHaveTextContent("Réessayez dans 2 h.")
  })

  it.each(["auth.reauthentication-required", "mfa.required"])("demande le code puis reprend après %s", async (code) => {
    let confirmed = false
    fakeApi({
      ...parts,
      "GET /me/export": () => (confirmed ? accountPart() : problem(403, code)),
      "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"], mfaEnabled: true }),
      "POST /auth/2fa/verify": () => {
        confirmed = true
        return Response.json({ accountId: "a", expiresIn: 900 })
      },
    })
    const files = captureDownloads()
    open()
    await download()

    await userEvent.type(await screen.findByLabelText(/code/i, { selector: "input" }), "123456")
    await userEvent.click(screen.getByRole("button", { name: "Vérifier" }))

    await waitFor(() => expect(files).toHaveLength(1))
  })

  it("propose de se connecter sans session", async () => {
    fakeApi({})
    open()
    await download()

    expect(await screen.findByRole("alert")).toHaveTextContent("Connectez-vous")
    expect(screen.getAllByRole("link", { name: "Se connecter" }).length).toBeGreaterThan(1)
  })
})
