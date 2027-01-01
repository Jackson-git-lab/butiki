import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { describeDevice } from "./device"

type Handler = () => Response

const problem = (status: number, code: string, extra: object = {}) =>
  Response.json({ status, code, ...extra }, { status, headers: { "Content-Type": "application/problem+json" } })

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
      if (key.startsWith("POST /auth/2fa/")) {
        const text = await request.clone().text()
        if (text) bodies.push(JSON.parse(text))
      }
      const handler = handlers[key]
      return handler ? handler() : problem(401, "auth.required")
    }),
  )
  return { calls, bodies }
}

const CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/141.0 Safari/537.36"
const IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) AppleWebKit/605.1.15 Version/19.0 Safari/604.1"

const device = (id: string, userAgent: string, current: boolean) => ({
  id,
  current,
  userAgent,
  createdAt: "2026-12-20T10:00:00Z",
  lastUsedAt: "2026-12-31T10:00:00Z",
  methods: current ? ["sms", "otp", "mfa"] : ["google"],
})

const both = () => Response.json([device("autre", IPHONE, false), device("ici", CHROME, true)])
const only = () => Response.json([device("ici", CHROME, true)])

const owner = () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], mfaEnabled: false })
const disabled = () => Response.json({ enabled: false, recoveryCodesRemaining: 0 })
const enabled = () => Response.json({ enabled: true, confirmedAt: "2026-12-01T00:00:00Z", recoveryCodesRemaining: 9 })

const base = (handlers: Record<string, Handler> = {}) => ({
  "GET /me": owner,
  "GET /me/sessions": only,
  "GET /auth/2fa": disabled,
  ...handlers,
})

const user = userEvent.setup({ delay: null })
const click = async (name: string) => user.click(await screen.findByRole("button", { name }))

const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/securite"] })} />)

afterEach(() => {
  vi.unstubAllGlobals()
  document.cookie = "XSRF-TOKEN=; max-age=0; path=/"
})

describe("appareils connectés", () => {
  it("liste cet appareil d’abord et déconnecte un autre", async () => {
    let closed = false
    const api = fakeApi(
      base({
        "GET /me/sessions": () => (closed ? only() : both()),
        "DELETE /me/sessions/autre": () => {
          closed = true
          return new Response(null, { status: 204 })
        },
      }),
    )
    open()

    const items = await screen.findAllByRole("listitem")
    expect(items[0]).toHaveTextContent("Chrome sur Windows")
    expect(items[0]).toHaveTextContent("Cet appareil")
    expect(items[0]).toHaveTextContent("validation en deux étapes")
    expect(items[1]).toHaveTextContent("Safari sur iPhone")
    expect(items[1]).toHaveTextContent("compte Google")

    await click("Déconnecter Safari sur iPhone")

    const status = await screen.findByText(/Appareil déconnecté/)
    await waitFor(() => expect(status).toHaveFocus())
    expect(api.calls).toContain("DELETE /me/sessions/autre")
    expect(screen.queryByText("Safari sur iPhone")).not.toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Déconnecter les autres appareils" })).not.toBeInTheDocument()
  })

  it("déconnecte tous les autres", async () => {
    const api = fakeApi(
      base({ "GET /me/sessions": both, "DELETE /me/sessions": () => new Response(null, { status: 204 }) }),
    )
    open()

    await click("Déconnecter les autres appareils")

    expect(await screen.findByText(/Autres appareils déconnectés/)).toBeInTheDocument()
    expect(api.calls).toContain("DELETE /me/sessions")
  })

  it("est ouverte à un employé, quelles que soient ses permissions", async () => {
    fakeApi(
      base({
        "GET /me": () =>
          Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_STAFF"], shopId: "s", shopPermissions: [] }),
      }),
    )
    open()

    expect(await screen.findByText("Chrome sur Windows")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Sécurité" })).toBeInTheDocument()
  })

  it("reconnaît les navigateurs qui se font passer pour d’autres", () => {
    expect(describeDevice("Mozilla/5.0 (Windows NT 10.0) Chrome/141.0 Safari/537.36 Edg/141.0")).toEqual({
      browser: "Edge",
      system: "Windows",
    })
    expect(describeDevice("Mozilla/5.0 (Linux; Android 16) SamsungBrowser/28.0 Chrome/130 Safari/537.36")).toEqual({
      browser: "Samsung Internet",
      system: "Android",
    })
    expect(describeDevice(undefined)).toEqual({ browser: undefined, system: undefined })
  })
})

describe("validation en deux étapes", () => {
  it("s’active avec le QR code et montre les codes de secours une fois", async () => {
    let active = false
    const codes = Array.from({ length: 10 }, (_, i) => `CODE-${i}`)
    const api = fakeApi(
      base({
        "GET /auth/2fa": () => (active ? enabled() : disabled()),
        "POST /auth/2fa/setup": () =>
          Response.json({ secret: "SECRET234", otpauthUri: "otpauth://totp/Butiki", expiresInSeconds: 600 }),
        "POST /auth/2fa/setup/confirm": () => {
          active = true
          return Response.json({ recoveryCodes: codes })
        },
      }),
    )
    open()

    await click("Activer")
    expect(await screen.findByRole("img", { name: /QR code/ })).toBeInTheDocument()
    expect(screen.getByText("SECRET234")).toBeInTheDocument()
    await user.type(screen.getByLabelText("Code à 6 chiffres affiché par l’application"), "123456")
    await click("Confirmer l’activation")

    expect(await screen.findByText("CODE-9")).toBeInTheDocument()
    expect(api.bodies).toContainEqual({ code: "123456" })
    await click("J’ai enregistré mes codes")

    expect(await screen.findByText(/Il vous reste 9 codes de secours/)).toBeInTheDocument()
    expect(screen.queryByText("CODE-9")).not.toBeInTheDocument()
  })

  it("demande de se reconnecter quand la connexion est trop ancienne", async () => {
    fakeApi(base({ "POST /auth/2fa/setup": () => problem(403, "auth.reauthentication-required") }))
    open()

    await click("Activer")

    expect(await screen.findByRole("button", { name: "Se reconnecter" })).toBeInTheDocument()
  })

  it("se désactive avec un code", async () => {
    let active = true
    const api = fakeApi(
      base({
        "GET /auth/2fa": () => (active ? enabled() : disabled()),
        "POST /auth/2fa/disable": () => {
          active = false
          return new Response(null, { status: 204 })
        },
      }),
    )
    open()

    await click("Désactiver")
    await user.type(screen.getByLabelText("Code de l’application d’authentification"), "654321")
    await click("Désactiver la validation")

    expect(await screen.findByText("Validation en deux étapes désactivée.")).toBeInTheDocument()
    expect(api.bodies).toContainEqual({ code: "654321" })
  })

  it("renouvelle les codes de secours et affiche un code refusé", async () => {
    let refused = true
    fakeApi(
      base({
        "GET /auth/2fa": enabled,
        "POST /auth/2fa/recovery-codes": () => {
          if (!refused) return Response.json({ recoveryCodes: ["NOUVEAU-1"] })
          refused = false
          return problem(400, "mfa.invalid-code", { remainingAttempts: 4 })
        },
      }),
    )
    open()

    await click("Nouveaux codes de secours")
    const field = screen.getByLabelText("Code à 6 chiffres affiché par l’application")
    await user.type(field, "111111")
    await click("Générer les codes")
    expect(await screen.findByRole("alert")).toHaveTextContent("Il vous reste 4 essais")

    await user.type(field, "222222")
    await click("Générer les codes")
    expect(await screen.findByText("NOUVEAU-1")).toBeInTheDocument()
  })
})
