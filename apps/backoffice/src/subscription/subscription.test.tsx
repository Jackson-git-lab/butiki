import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const SUBSCRIPTION = `/shops/${SHOP_ID}/subscription`
const CHECKOUT = `${SUBSCRIPTION}/checkout`
const PAYMENT_TOKEN = "AAAAAAAAAAAAAAAAAAAAAA.BBBBBBBBBBBBBBBBBBBBBB"
const LINK_TOKEN = `${"A".repeat(32)}.${"B".repeat(22)}`

const subscription = (extra: Record<string, unknown> = {}) => ({
  status: "TRIALING",
  planCode: "ESSENTIEL",
  planName: "Essentiel",
  trialEndsAt: "2027-01-01T00:00:00Z",
  paymentAvailable: true,
  publishable: false,
  pricing: { currency: "XOF", amount: 5000, feeAmount: 153, grossAmount: 5153 },
  quotas: { products: { used: 4, max: 50 }, maxStaff: 1 },
  ...extra,
})

const checkoutResponse = {
  chargeId: "0193a8f2-7c1e-7d4a-9b1c-cccccccccccc",
  status: "OPEN",
  paymentToken: PAYMENT_TOKEN,
  grossAmount: 5153,
  feeAmount: 153,
  currency: "XOF",
  periodStart: "2027-01-01T00:00:00Z",
  periodEnd: "2027-02-01T00:00:00Z",
}

const payment = (extra: Record<string, unknown> = {}) => ({
  status: "REQUESTED",
  redirectUrl: "https://pay.wave.com/m/abc",
  expiresAt: "2026-12-18T12:00:00Z",
  grossAmount: 5153,
  feeAmount: 153,
  currency: "XOF",
  retryable: false,
  ...extra,
})

const problem = (status: number, code: string) => Response.json({ status, code }, { status })

type Call = { method: string; path: string; body: unknown }
let calls: Call[] = []

/** Clés « MÉTHODE /chemin » ; un chemin seul vaut pour GET. */
function fakeApi(responses: Record<string, () => Response>, roles = ["SHOP_OWNER"]) {
  calls = []
  const handlers: Record<string, () => Response> = {
    "/me": () => Response.json({ accountId: "a", roles, shopId: SHOP_ID }),
    [`/shops/${SHOP_ID}`]: () =>
      Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", country: "CI", currency: "XOF" }),
    [SUBSCRIPTION]: () => Response.json(subscription()),
    [`/shops/${SHOP_ID}/invoices`]: () => Response.json([]),
    ...responses,
  }
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const path = new URL(request.url).pathname.replace(/^\/api/, "")
      const text = request.method === "GET" ? "" : await request.clone().text()
      calls.push({ method: request.method, path, body: text ? JSON.parse(text) : undefined })
      const handler = handlers[request.method === "GET" ? path : `${request.method} ${path}`] ?? handlers[path]
      return handler && (request.method === "GET" || handlers[`${request.method} ${path}`])
        ? handler()
        : new Response(null, { status: 204 })
    }),
  )
}

const open = (path: string) =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
const text = (element: Element) => element.textContent!.replace(/\s+/g, " ")

afterEach(() => vi.unstubAllGlobals())

describe("offre et facturation", () => {
  it("affiche l'offre, les frais et le total, puis suit le paiement jusqu'à Wave", async () => {
    fakeApi({
      [`/shops/${SHOP_ID}/invoices`]: () => new Response(null, { status: 404 }),
      [`POST ${CHECKOUT}`]: () => Response.json(checkoutResponse),
      [`/payments/public/${PAYMENT_TOKEN}`]: () => Response.json(payment()),
    })
    open("/offres")

    expect(await screen.findByRole("heading", { name: "Offre et facturation" })).toBeInTheDocument()
    expect(screen.getByText("Essai gratuit", { selector: "[data-slot=badge]" })).toBeInTheDocument()
    expect(text(screen.getByText("Prix de la période").nextElementSibling!)).toBe("5 000 FCFA")
    expect(text(screen.getByText("Frais de paiement Wave").nextElementSibling!)).toBe("153 FCFA")
    expect(text(screen.getByText("Total à payer").nextElementSibling!)).toBe("5 153 FCFA")
    expect(screen.getByText(/Produits : 4 sur 50/)).toBeInTheDocument()
    // La route des factures répond 404 (pas encore déployée) : liste vide, pas d'erreur.
    expect(screen.getByText("Factures")).toBeInTheDocument()
    expect(await screen.findByText(/Aucune facture pour l’instant/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole("button", { name: /Payer 5.153.FCFA par Wave/ }))

    expect(await screen.findByRole("heading", { name: "Confirmez dans Wave" })).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Ouvrir Wave" })).toHaveAttribute("href", "https://pay.wave.com/m/abc")
    expect(calls.find((c) => c.method === "POST")?.body).toEqual({ planCode: "ESSENTIEL", expectedGrossAmount: 5153 })
  })

  it("écrit « sans limite » plutôt que le plafond d'une offre illimitée", async () => {
    fakeApi({
      [SUBSCRIPTION]: () =>
        Response.json(subscription({ quotas: { products: { used: 4, max: 1_000_000 }, maxStaff: 10 } })),
    })
    open("/offres")

    expect(await screen.findByText("Produits : 4, sans limite")).toBeInTheDocument()
  })

  it("garde le prix de l'échéance ouverte et annonce le prix à venir", async () => {
    fakeApi({
      [SUBSCRIPTION]: () =>
        Response.json(
          subscription({
            status: "PAST_DUE",
            graceEndsAt: "2027-01-10T00:00:00Z",
            pricing: { currency: "XOF", amount: 6000, feeAmount: 184, grossAmount: 6184 },
            openCharge: checkoutResponse,
            upcomingPrice: { currency: "XOF", amount: 7000, validFrom: "2027-03-01T12:00:00Z" },
          }),
        ),
    })
    open("/offres")

    expect(await screen.findByText(/À partir du 1.* mars 2027.*7.000.FCFA/)).toBeInTheDocument()
    expect(text(screen.getByText("Prix de la période").nextElementSibling!)).toBe("5 000 FCFA")
    expect(text(screen.getByText("Total à payer").nextElementSibling!)).toBe("5 153 FCFA")
  })

  it("liste les factures avec un lien de téléchargement quand le PDF est prêt", async () => {
    const base = {
      issuedAt: "2027-01-02T00:00:00Z",
      periodStart: "2027-01-01T00:00:00Z",
      periodEnd: "2027-02-01T00:00:00Z",
    }
    fakeApi({
      [`/shops/${SHOP_ID}/invoices`]: () =>
        Response.json([
          { ...base, id: "i1", number: "BTK-2027-000001", totalAmount: 5000, currency: "XOF", pdfAvailable: true },
          { ...base, id: "i2", number: "BTK-2027-000002", totalAmount: 5000, currency: "XOF", pdfAvailable: false },
        ]),
    })
    open("/offres")
    expect(await screen.findByText("BTK-2027-000001")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Télécharger la facture BTK-2027-000001" }).getAttribute("href")).toMatch(
      new RegExp(`/api/shops/${SHOP_ID}/invoices/i1/pdf$`),
    )
    expect(screen.getByText("PDF en préparation")).toBeInTheDocument()
  })

  it("montre un paiement réussi puis recharge l'abonnement", async () => {
    // Les bandeaux de la mise en page lisent aussi l'abonnement : on compte seulement après le clic.
    let paid = false
    let reads = 0
    fakeApi({
      [SUBSCRIPTION]: () => {
        if (paid) reads++
        return Response.json(
          paid ? subscription({ status: "ACTIVE", currentPeriodEnd: "2027-02-01T00:00:00Z" }) : subscription(),
        )
      },
      [`POST ${CHECKOUT}`]: () => {
        paid = true
        return Response.json(checkoutResponse)
      },
      [`/payments/public/${PAYMENT_TOKEN}`]: () =>
        Response.json(payment({ status: "SUCCEEDED", redirectUrl: undefined })),
    })
    open("/offres")
    await userEvent.click(await screen.findByRole("button", { name: /Payer/ }))

    expect(await screen.findByRole("heading", { name: "Paiement reçu" })).toBeInTheDocument()
    await waitFor(() => expect(reads).toBeGreaterThan(0))
  })

  it("propose de réessayer après un paiement échoué", async () => {
    fakeApi({
      [`POST ${CHECKOUT}`]: () => Response.json(checkoutResponse),
      [`/payments/public/${PAYMENT_TOKEN}`]: () =>
        Response.json(payment({ status: "FAILED", redirectUrl: undefined, retryable: true })),
      [`POST /payments/public/${PAYMENT_TOKEN}/attempts`]: () => Response.json(payment()),
    })
    open("/offres")
    await userEvent.click(await screen.findByRole("button", { name: /Payer/ }))

    expect(await screen.findByRole("heading", { name: "Paiement non abouti" })).toBeInTheDocument()
    await userEvent.click(screen.getByRole("button", { name: "Réessayer" }))
    await waitFor(() => expect(calls.some((c) => c.method === "POST" && c.path.endsWith("/attempts"))).toBe(true))
  })

  it("annonce « Wave indisponible » sans prélèvement", async () => {
    fakeApi({
      [`POST ${CHECKOUT}`]: () => Response.json(checkoutResponse),
      [`/payments/public/${PAYMENT_TOKEN}`]: () =>
        Response.json(payment({ status: "REQUEST_FAILED", redirectUrl: undefined })),
    })
    open("/offres")
    await userEvent.click(await screen.findByRole("button", { name: /Payer/ }))

    expect(await screen.findByRole("heading", { name: "Wave indisponible" })).toBeInTheDocument()
  })

  it("recharge le montant quand il a changé (409) et dit pourquoi", async () => {
    let changed = false
    fakeApi({
      [SUBSCRIPTION]: () =>
        Response.json(
          subscription({
            pricing: {
              currency: "XOF",
              amount: 5000,
              feeAmount: changed ? 160 : 153,
              grossAmount: changed ? 5160 : 5153,
            },
          }),
        ),
      [`POST ${CHECKOUT}`]: () => {
        changed = true
        return problem(409, "subscription.amount-changed")
      },
    })
    open("/offres")
    await userEvent.click(await screen.findByRole("button", { name: /Payer 5.153/ }))

    expect(await screen.findByRole("alert")).toHaveTextContent("Le montant a changé")
    expect(await screen.findByRole("button", { name: /Payer 5.160/ })).toBeInTheDocument()
  })

  it("traduit les autres refus 409", async () => {
    fakeApi({ [`POST ${CHECKOUT}`]: () => problem(409, "subscription.payment-unavailable") })
    open("/offres")
    await userEvent.click(await screen.findByRole("button", { name: /Payer/ }))

    expect(await screen.findByRole("alert")).toHaveTextContent("Le paiement en ligne n’est pas disponible")
  })

  it("n'est pas ouverte à un employé", async () => {
    fakeApi({}, ["SHOP_STAFF"])
    const router = createMemoryRouter(routes, { initialEntries: ["/offres"] })
    render(<RouterProvider router={router} />)

    await waitFor(() => expect(router.state.location.pathname).toBe("/partager"))
    expect(screen.queryByRole("button", { name: /Payer/ })).not.toBeInTheDocument()
    expect(screen.queryByRole("heading", { name: "Factures" })).not.toBeInTheDocument()
  })

  it("n'offre pas de paiement quand le pays ne peut pas payer en ligne", async () => {
    fakeApi({ [SUBSCRIPTION]: () => Response.json(subscription({ paymentAvailable: false, pricing: undefined })) })
    open("/offres")

    expect(await screen.findByText(/pas encore possible/)).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: /Payer/ })).not.toBeInTheDocument()
  })
})

describe("bandeaux", () => {
  const dashboard = () => Response.json({ status: 500 }, { status: 500 })

  it("annonce les jours d'essai restants avec un lien vers l'offre pour le propriétaire", async () => {
    vi.useFakeTimers({ toFake: ["Date"] })
    vi.setSystemTime(new Date("2026-12-30T00:00:00Z"))
    try {
      fakeApi({ [`/shops/${SHOP_ID}/dashboard`]: dashboard })
      open("/parametres")

      const notice = await screen.findByRole("status")
      expect(notice).toHaveTextContent("Essai gratuit : 2 jours restants")
      expect(within(notice).getByRole("link", { name: "Voir l’offre" })).toHaveAttribute("href", "/offres")
    } finally {
      vi.useRealTimers()
    }
  })

  it("annonce la grâce avec sa date de fin", async () => {
    fakeApi({
      [SUBSCRIPTION]: () => Response.json(subscription({ status: "PAST_DUE", graceEndsAt: "2026-12-25T12:00:00Z" })),
    })
    open("/parametres")

    expect(await screen.findByRole("status")).toHaveTextContent(/reste en ligne jusqu’au 25 décembre 2026/)
  })

  it("annonce la suspension par la plateforme, avant l'abonnement", async () => {
    fakeApi({
      [`/shops/${SHOP_ID}`]: () =>
        Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", country: "CI", moderation: "SUSPENDED" }),
      [SUBSCRIPTION]: () => Response.json(subscription({ status: "PAUSED" })),
    })
    open("/parametres")

    const notice = await screen.findByRole("status")
    expect(notice).toHaveTextContent("Votre boutique est suspendue par Butiki")
    expect(screen.queryByRole("link", { name: "Voir l’offre" })).not.toBeInTheDocument()
  })

  it("ne lit pas l'abonnement et n'annonce rien à un employé", async () => {
    fakeApi({ [SUBSCRIPTION]: () => Response.json(subscription({ status: "PAUSED" })) }, ["SHOP_STAFF"])
    open("/partager")

    expect(await screen.findByRole("heading", { name: "Partager ma boutique" })).toBeInTheDocument()
    await waitFor(() => expect(calls.filter((c) => c.path === "/me").length).toBeGreaterThan(1))
    expect(screen.queryByText(/Votre boutique est en pause/)).not.toBeInTheDocument()
    expect(calls.some((c) => c.path === SUBSCRIPTION)).toBe(false)
  })

  it("n'affiche rien pour un abonnement actif", async () => {
    fakeApi({ [SUBSCRIPTION]: () => Response.json(subscription({ status: "ACTIVE" })) })
    open("/parametres")

    await screen.findByRole("heading", { name: "Paramètres" })
    await waitFor(() => expect(calls.some((c) => c.path === SUBSCRIPTION)).toBe(true))
    expect(screen.queryByRole("status")).not.toBeInTheDocument()
  })
})

describe("lien de renouvellement", () => {
  const page = {
    planName: "Essentiel",
    periodStart: "2027-01-01T00:00:00Z",
    periodEnd: "2027-02-01T00:00:00Z",
    paymentAvailable: true,
    grossAmount: 5153,
    feeAmount: 153,
    currency: "XOF",
  }
  const PAGE = `/public/renewals/${LINK_TOKEN}`

  it("répond pareil pour tout lien invalide (404)", async () => {
    fakeApi({ [PAGE]: () => new Response(null, { status: 404 }) })
    open(`/r/${LINK_TOKEN}`)

    expect(await screen.findByRole("alert")).toHaveTextContent("Ce lien n’est plus valable")
    expect(screen.queryByRole("button", { name: /Payer/ })).not.toBeInTheDocument()
  })

  it("montre la période et paie avec le montant vu", async () => {
    fakeApi({
      [PAGE]: () => Response.json(page),
      [`POST ${PAGE}/checkout`]: () => Response.json(checkoutResponse),
      [`/payments/public/${PAYMENT_TOKEN}`]: () => Response.json(payment()),
    })
    open(`/r/${LINK_TOKEN}`)

    expect(await screen.findByText("Offre Essentiel")).toBeInTheDocument()
    expect(text(screen.getByText("Total à payer").nextElementSibling!)).toBe("5 153 FCFA")
    await userEvent.click(screen.getByRole("button", { name: /Payer 5.153.FCFA par Wave/ }))

    expect(await screen.findByRole("heading", { name: "Confirmez dans Wave" })).toBeInTheDocument()
    expect(calls.find((c) => c.method === "POST" && c.path.endsWith("/checkout"))?.body).toEqual({
      expectedGrossAmount: 5153,
    })
  })

  it("recharge le montant après un 409 AMOUNT_CHANGED", async () => {
    let reads = 0
    fakeApi({
      [PAGE]: () => Response.json(++reads === 1 ? page : { ...page, grossAmount: 5160, feeAmount: 160 }),
      [`POST ${PAGE}/checkout`]: () => problem(409, "subscription.amount-changed"),
    })
    open(`/r/${LINK_TOKEN}`)
    await userEvent.click(await screen.findByRole("button", { name: /Payer 5.153/ }))

    expect(await screen.findByRole("alert")).toHaveTextContent("Le montant a changé")
    expect(await screen.findByRole("button", { name: /Payer 5.160/ })).toBeInTheDocument()
  })

  it("dit d'attendre après trop de tentatives (429)", async () => {
    fakeApi({ [PAGE]: () => new Response(null, { status: 429, headers: { "Retry-After": "60" } }) })
    open(`/r/${LINK_TOKEN}`)

    expect(await screen.findByRole("alert")).toHaveTextContent("Trop de tentatives")
  })
})

describe("retour de paiement", () => {
  it("lit le statut chez Paiements, pas dans l'adresse", async () => {
    fakeApi({
      [`/payments/public/${PAYMENT_TOKEN}`]: () =>
        Response.json(payment({ status: "SUCCEEDED", redirectUrl: undefined })),
    })
    open(`/r/retour?t=${PAYMENT_TOKEN}&status=failed`)

    expect(await screen.findByRole("heading", { name: "Paiement reçu" })).toBeInTheDocument()
  })

  it("refuse un jeton mal formé sans appeler l'API", async () => {
    fakeApi({})
    open("/r/retour?t=n-importe-quoi")

    expect(await screen.findByRole("alert")).toHaveTextContent("lien de retour est invalide")
    expect(calls.some((c) => c.path.startsWith("/payments"))).toBe(false)
  })
})
