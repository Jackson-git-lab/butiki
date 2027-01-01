import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { api, onSessionLost } from "../api"
import { routes } from "../routes"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

type Handler = (request: Request) => Response | Promise<Response>

const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json({ status, code, ...extra }, { status, headers: { "Content-Type": "application/problem+json" } })
const json = (data: unknown) => () => Response.json(data)
const empty = () => new Response(null, { status: 204 })

/** Fausse API derrière fetch : « MÉTHODE /chemin » → réponse. Sans réponse prévue : 404. */
function fakeApi(handlers: Record<string, Handler>) {
  const requests: Request[] = []
  const key = (request: Request) => `${request.method} ${new URL(request.url).pathname.replace(/^\/api/, "")}`
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      requests.push(request)
      return handlers[key(request)]?.(request) ?? problem(404, "not-found")
    }),
  )
  return { calls: (wanted: string) => requests.filter((request) => key(request) === wanted) }
}

const staff = { staff: true, mfaEnabled: true, mfaRequired: false, roles: ["CUSTOMER", "ADMIN"] }
const shop = {
  id: "s1",
  slug: "chez-awa",
  name: "Chez Awa",
  country: "CI",
  status: "PUBLISHED",
  paused: false,
  moderation: "ACTIVE",
  createdAt: "2026-12-01T10:00:00Z",
}
const record = { summary: shop, category: "FOOD", template: "GROCERY", ownerAccountId: "o1", history: [] }
const transfers = { blocked: {}, stuck: 0 }
const console_: Record<string, Handler> = {
  "GET /admin/overview": json({
    generatedAt: "2026-12-01T10:00:00Z",
    shops: [],
    orders: [],
    subscriptions: [],
    verificationsToReview: 0,
    openReports: 0,
  }),
  "GET /admin/payments/summary": json({
    payouts: transfers,
    refunds: transfers,
    platformPayouts: transfers,
    amountMismatches: 0,
    orphanPayments: 0,
    statementGaps: 0,
    openRiskCases: 0,
  }),
  "GET /admin/shops": json({ items: [shop], total: 1, limit: 20, offset: 0 }),
  "GET /admin/shops/s1": json(record),
}

function renderApp() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <RouterProvider router={createMemoryRouter(routes)} />
    </QueryClientProvider>,
  )
}

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const click = async (name: string) => fireEvent.click(await screen.findByRole("button", { name }))
const APP_CODE = "Code de l’application d’authentification"
const title = (name: string) => screen.findByRole("heading", { name })

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe("renouvellement de la session", () => {
  const shops = () => api.commerce.GET("/admin/shops", { params: { query: { limit: 20, offset: 0 } } })

  it("n'en fait qu'un pour des appels simultanés, puis rejoue chacun une fois", async () => {
    let fresh = false
    const fake = fakeApi({
      "GET /admin/shops": () => (fresh ? Response.json({ items: [] }) : problem(401, "auth.required")),
      "POST /auth/refresh": async () => {
        await new Promise((resolve) => setTimeout(resolve, 20))
        fresh = true
        return Response.json({ accountId: "a", expiresInSeconds: 300 })
      },
    })

    const results = await Promise.all([shops(), shops(), shops()])

    expect(results.map((r) => r.response.status)).toEqual([200, 200, 200])
    expect(fake.calls("POST /auth/refresh")).toHaveLength(1)
    expect(fake.calls("POST /auth/refresh")[0]!.headers.get("X-XSRF-TOKEN")).toBe("jeton-csrf")
    expect(fake.calls("GET /admin/shops")).toHaveLength(6)
  })

  it("rejoue une écriture avec son contenu, une seule fois même si le 401 revient", async () => {
    const fake = fakeApi({
      "POST /admin/shops/s1/moderation": () => problem(401, "auth.required"),
      "POST /auth/refresh": json({}),
    })

    const { response } = await api.commerce.POST("/admin/shops/{id}/moderation", {
      params: { path: { id: "s1" } },
      body: { action: "SUSPEND", reason: "Contrefaçon" },
    })

    expect(response.status).toBe(401)
    const sent = fake.calls("POST /admin/shops/s1/moderation")
    expect(sent).toHaveLength(2)
    expect(await sent[1]!.json()).toEqual({ action: "SUSPEND", reason: "Contrefaçon" })
    expect(fake.calls("POST /auth/refresh")).toHaveLength(1)
  })

  it("rejoue quand un autre onglet vient de renouveler", async () => {
    let attempts = 0
    fakeApi({
      "GET /admin/shops": () => (attempts++ ? Response.json({ items: [] }) : problem(401, "auth.required")),
      "POST /auth/refresh": () => problem(401, "session.superseded"),
    })

    expect((await shops()).response.status).toBe(200)
  })

  it("signale la session perdue sans rejouer", async () => {
    const lost = vi.fn()
    const stop = onSessionLost(lost)
    const fake = fakeApi({
      "GET /admin/shops": () => problem(401, "auth.required"),
      "POST /auth/refresh": () => problem(401, "session.reused"),
    })

    expect((await shops()).response.status).toBe(401)
    expect(lost).toHaveBeenCalledTimes(1)
    expect(fake.calls("GET /admin/shops")).toHaveLength(1)
    stop()
  })

  it("ramène à la connexion quand la session est perdue en cours d'usage", async () => {
    let alive = true
    fakeApi({
      ...console_,
      "GET /me": json(staff),
      "GET /admin/shops/s1": () => (alive ? Response.json(record) : problem(401, "auth.required")),
      "POST /auth/refresh": () => problem(401, "session.invalid"),
    })
    renderApp()
    await screen.findByText("Chez Awa")
    alive = false
    await click("Ouvrir Chez Awa")

    expect(await title("Connexion à l’administration")).toBeInTheDocument()
    expect(screen.queryByText("Chez Awa")).not.toBeInTheDocument()
  })
})

describe("connexion", () => {
  it("demande le code reçu puis celui de l'application, sans Google ni inscription", async () => {
    let session: "none" | "restricted" | "full" = "none"
    const fake = fakeApi({
      ...console_,
      "GET /me": () =>
        session === "none"
          ? problem(401, "auth.required")
          : Response.json(session === "full" ? staff : { mfaEnabled: true, mfaRequired: true, staff: false }),
      "POST /auth/refresh": () => problem(401, "session.missing"),
      "POST /auth/email": json({ resendInSeconds: 60 }),
      "POST /auth/email/verify": () => {
        session = "restricted"
        return Response.json({})
      },
      "POST /auth/2fa/verify": () => {
        session = "full"
        return Response.json({})
      },
    })
    renderApp()

    await title("Connexion à l’administration")
    expect(screen.queryByText(/Google/)).not.toBeInTheDocument()
    type("Adresse e-mail", " Awa@Butiki.ci ")
    await click("Recevoir le code")
    await screen.findByLabelText("Code à 6 chiffres")
    type("Code à 6 chiffres", "123456")
    await click("Valider")

    await title("Validation en deux étapes")
    expect(fake.calls("GET /admin/shops")).toHaveLength(0)
    type(APP_CODE, "654321")
    await click("Vérifier")

    expect(await title("Boutiques")).toBeInTheDocument()
    expect(await fake.calls("POST /auth/email/verify")[0]!.json()).toEqual({
      email: "awa@butiki.ci",
      code: "123456",
    })
    expect(await fake.calls("POST /auth/2fa/verify")[0]!.json()).toEqual({ code: "654321" })
  })

  it("annonce un code faux, puis le blocage", async () => {
    let attempts = 0
    fakeApi({
      "GET /me": json({ mfaEnabled: true, mfaRequired: true, staff: false }),
      "POST /auth/2fa/verify": () =>
        attempts++
          ? problem(429, "mfa.locked", { retryAfterSeconds: 900 })
          : problem(400, "mfa.invalid-code", { remainingAttempts: 1 }),
    })
    renderApp()

    await title("Validation en deux étapes")
    type(APP_CODE, "000000")
    await click("Vérifier")
    expect(await screen.findByRole("alert")).toHaveTextContent("Il vous reste 1 essai.")

    type(APP_CODE, "000001")
    await click("Vérifier")
    await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("réessayez dans 15 minutes"))
    expect(screen.getByLabelText(APP_CODE)).toBeDisabled()
    expect(screen.getByRole("button", { name: "Vérifier" })).toBeDisabled()
  })

  it("revient à la connexion si la session a expiré avant le code", async () => {
    let alive = true
    fakeApi({
      "GET /me": () =>
        alive ? Response.json({ mfaEnabled: true, mfaRequired: true, staff: false }) : problem(401, "auth.required"),
      "POST /auth/refresh": () => problem(401, "session.invalid"),
      "POST /auth/2fa/verify": () => {
        alive = false
        return problem(401, "session.invalid")
      },
    })
    renderApp()

    await title("Validation en deux étapes")
    type(APP_CODE, "123456")
    await click("Vérifier")

    expect(await title("Connexion à l’administration")).toBeInTheDocument()
  })

  it("accepte un code de secours", async () => {
    const fake = fakeApi({
      "GET /me": json({ mfaEnabled: true, mfaRequired: true, staff: false }),
      "POST /auth/2fa/verify": json({}),
    })
    renderApp()

    await click("Utiliser un code de secours")
    type("Code de secours", "ABCD-EFGH-JKLM")
    await click("Vérifier")

    await waitFor(() => expect(fake.calls("POST /auth/2fa/verify")).toHaveLength(1))
    expect(await fake.calls("POST /auth/2fa/verify")[0]!.json()).toEqual({ recoveryCode: "ABCD-EFGH-JKLM" })
  })

  it("refuse un compte sans rôle d'équipe et permet de se déconnecter", async () => {
    const fake = fakeApi({
      "GET /me": json({ staff: false, mfaEnabled: false, mfaRequired: false }),
      "POST /auth/logout": empty,
    })
    renderApp()

    expect(await title("Accès refusé")).toBeInTheDocument()
    expect(fake.calls("GET /admin/shops")).toHaveLength(0)
    await click("Se déconnecter")

    expect(await title("Connexion à l’administration")).toBeInTheDocument()
    expect(fake.calls("POST /auth/logout")[0]!.headers.get("X-XSRF-TOKEN")).toBe("jeton-csrf")
  })

  it("garde la console ouverte si la déconnexion échoue", async () => {
    fakeApi({ ...console_, "GET /me": json(staff), "POST /auth/logout": () => problem(503, "unavailable") })
    renderApp()

    await click("Se déconnecter")

    expect(await screen.findByText(/votre session reste ouverte/)).toBeInTheDocument()
    expect(screen.getByRole("heading", { name: "Boutiques" })).toBeInTheDocument()
  })

  it("active la validation en deux étapes et montre les codes de secours une fois", async () => {
    let active = false
    const codes = Array.from({ length: 10 }, (_, i) => `CODE-${i}`)
    const fake = fakeApi({
      ...console_,
      "GET /me": () => Response.json({ staff: true, mfaEnabled: active, mfaRequired: false }),
      "POST /auth/2fa/setup": json({ secret: "JBSWY3DP", otpauthUri: "otpauth://totp/Butiki:a?secret=JBSWY3DP" }),
      "POST /auth/2fa/setup/confirm": () => {
        active = true
        return Response.json({ recoveryCodes: codes })
      },
    })
    renderApp()

    await title("Activer la validation en deux étapes")
    expect(fake.calls("POST /auth/2fa/setup")).toHaveLength(0)
    await click("Commencer l’activation")
    expect(await screen.findByText("JBSWY3DP")).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole("img", { name: /QR code/ }).querySelector("svg")).not.toBeNull())
    type("Code à 6 chiffres affiché par l’application", "123456")
    await click("Activer")

    await title("Vos codes de secours")
    expect(screen.getAllByRole("listitem")).toHaveLength(10)
    expect(screen.queryByText("JBSWY3DP")).not.toBeInTheDocument()
    await click("J’ai enregistré mes codes")

    expect(await title("Boutiques")).toBeInTheDocument()
    expect(screen.queryByText("CODE-0")).not.toBeInTheDocument()
  })

  it("demande de se reconnecter si la connexion est trop ancienne pour activer", async () => {
    fakeApi({
      "GET /me": json({ staff: true, mfaEnabled: false, mfaRequired: false }),
      "POST /auth/2fa/setup": () => problem(403, "auth.reauthentication-required"),
    })
    renderApp()

    await click("Commencer l’activation")

    expect(await screen.findByText(/Votre connexion est trop ancienne/)).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Se déconnecter" })).toBeInTheDocument()
  })
})

describe("authentification récente exigée", () => {
  const stale = () => problem(403, "auth.reauthentication-required")

  async function suspend(moderation: Handler) {
    const fake = fakeApi({
      ...console_,
      "GET /me": json(staff),
      "POST /admin/shops/s1/moderation": moderation,
      "POST /auth/2fa/verify": json({}),
    })
    renderApp()
    await click("Ouvrir Chez Awa")
    fireEvent.click(await screen.findByRole("radio", { name: "Suspendre" }))
    type("Motif", "Contrefaçon signalée")
    await click("Décider")
    await click("Confirmer")
    await screen.findByRole("dialog")
    return fake
  }

  it("demande le code puis rejoue l'action une fois", async () => {
    let attempts = 0
    const fake = await suspend(() => (attempts++ ? Response.json(record) : stale()))

    type(APP_CODE, "123456")
    await click("Vérifier")

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument())
    await waitFor(() => expect(fake.calls("POST /admin/shops/s1/moderation")).toHaveLength(2))
    expect(fake.calls("POST /auth/2fa/verify")).toHaveLength(1)
    expect(screen.queryByRole("alert")).not.toBeInTheDocument()
  })

  it("ne rejoue pas une deuxième fois si le refus persiste", async () => {
    const fake = await suspend(stale)

    type(APP_CODE, "123456")
    await click("Vérifier")

    expect(await screen.findByText(/Confirmez à nouveau votre identité/)).toBeInTheDocument()
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument()
    expect(fake.calls("POST /admin/shops/s1/moderation")).toHaveLength(2)
  })

  it("n'envoie rien de plus si la personne annule", async () => {
    const fake = await suspend(stale)

    await click("Annuler")

    expect(await screen.findByText(/Confirmez à nouveau votre identité/)).toBeInTheDocument()
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument()
    expect(fake.calls("POST /admin/shops/s1/moderation")).toHaveLength(1)
    expect(fake.calls("POST /auth/2fa/verify")).toHaveLength(0)
  })
})
