import { configure, render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const AWA = "0193a8f2-7c1e-7d4a-9b1c-111111111111"
const KOFI = "0193a8f2-7c1e-7d4a-9b1c-222222222222"
const ORDER_ID = "0193a8f2-7c1e-7d4a-9b1c-dddddddddddd"

const customer = (extra: Record<string, unknown> = {}) => ({
  id: AWA,
  name: "Awa Traoré",
  phone: "+2250700000001",
  email: "awa@exemple.ci",
  smsMarketingConsent: true,
  smsConsentChangedAt: "2026-12-01T08:00:00Z",
  emailMarketingConsent: false,
  emailConsentChangedAt: "2026-12-02T08:00:00Z",
  ordersCount: 3,
  totalSpentAmount: 45000,
  currency: "XOF",
  lastOrderAt: "2026-12-10T09:00:00Z",
  erased: false,
  createdAt: "2026-11-01T09:00:00Z",
  ...extra,
})
const kofi = customer({ id: KOFI, name: undefined, email: undefined, phone: "+2250700000002", ordersCount: 1 })

const detail = (c = customer()) => ({
  customer: c,
  addresses: [
    {
      id: "ad1",
      area: "Cocody",
      district: "Angré",
      landmark: "Près de la pharmacie",
      useCount: 2,
      lastUsedAt: "2026-12-10T09:00:00Z",
    },
  ],
  orders: [
    {
      id: ORDER_ID,
      number: "1042",
      status: "PAID",
      paymentMethod: "WAVE",
      createdAt: "2026-12-10T09:00:00Z",
      customerPhone: "+2250700000001",
      itemCount: 2,
      discountAmount: 0,
      totalAmount: 15000,
      currency: "XOF",
    },
  ],
})

type Handler = (request: Request) => Response | Promise<Response>

function fakeApi(handlers: Record<string, Handler>) {
  const requests: Request[] = []
  const keyOf = (r: Request) => `${r.method} ${new URL(r.url).pathname.replace(/^\/api/, "")}`
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      requests.push(request.clone())
      if (keyOf(request) === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      const handler = handlers[keyOf(request)]
      return handler ? handler(request) : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return {
    all: (key: string) => requests.filter((r) => keyOf(r) === key),
    find: (key: string) => requests.find((r) => keyOf(r) === key),
  }
}

const base = {
  "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID }),
  [`GET /shops/${SHOP_ID}`]: () =>
    Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT", country: "CI", currency: "XOF" }),
  [`GET /shops/${SHOP_ID}/legal`]: () =>
    Response.json({ sellerName: "Awa", address: "Cocody", email: "a@b.ci", phone: "+2250700000000" }),
}

const page = (items: unknown[], extra: Record<string, unknown> = {}) => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
  ...extra,
})

const listKey = `GET /shops/${SHOP_ID}/customers`
const itemPath = `/shops/${SHOP_ID}/customers/${AWA}`
const user = userEvent.setup({ delay: null })
const open = (path = "/clients") =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json({ status, code, ...extra }, { status })

// Les écrans enchaînent plusieurs requêtes : on laisse de la marge aux machines chargées.
configure({ asyncUtilTimeout: 60_000 })

afterEach(() => vi.unstubAllGlobals())

describe("liste des clients", () => {
  it("affiche les clients avec leurs compteurs et mène à la fiche", async () => {
    fakeApi({ ...base, [listKey]: () => Response.json(page([customer(), kofi])) })
    open()

    const link = await screen.findAllByRole("link", { name: "Awa Traoré" })
    expect(link[0]).toHaveAttribute("href", `/clients/${AWA}`)
    expect(screen.getAllByText("+2250700000002").length).toBeGreaterThan(0)
    expect(screen.getByText("2 clients")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Clients" })).toHaveAttribute("href", "/clients")
  })

  it("recherche avec un délai puis revient à la première page", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: (r) => {
        const q = new URL(r.url).searchParams.get("q")
        return Response.json(q ? page([kofi]) : page([customer(), kofi], { totalPages: 2, totalItems: 30 }))
      },
    })
    open()
    await screen.findAllByText("Awa Traoré")

    await user.click(screen.getByRole("button", { name: "Suivante" }))
    await waitFor(() => expect(new URL(api.all(listKey).at(-1)!.url).searchParams.get("page")).toBe("1"))

    await user.type(screen.getByRole("searchbox", { name: "Rechercher un client" }), "0002")
    await waitFor(() => expect(new URL(api.all(listKey).at(-1)!.url).searchParams.get("q")).toBe("0002"))
    const last = new URL(api.all(listKey).at(-1)!.url)
    expect(last.searchParams.get("page")).toBe("0")
    // Une seule requête de recherche, pas une par frappe.
    expect(api.all(listKey).filter((r) => new URL(r.url).searchParams.get("q"))).toHaveLength(1)
    await waitFor(() => expect(screen.queryByText("Awa Traoré")).not.toBeInTheDocument())
  })

  it("pagine", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: (r) =>
        Response.json(
          page([customer()], { page: Number(new URL(r.url).searchParams.get("page")), totalPages: 3, totalItems: 50 }),
        ),
    })
    open()
    expect(await screen.findByText("Page 1 sur 3")).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Précédente" })).toBeDisabled()
    await user.click(screen.getByRole("button", { name: "Suivante" }))
    expect(await screen.findByText("Page 2 sur 3")).toBeInTheDocument()
    expect(new URL(api.all(listKey).at(-1)!.url).searchParams.get("page")).toBe("1")
  })

  it("explique l'état vide et l'absence de résultat", async () => {
    fakeApi({ ...base, [listKey]: () => Response.json(page([])) })
    open()
    expect(await screen.findByText("Pas encore de client")).toBeInTheDocument()
    await user.type(screen.getByRole("searchbox"), "zzz")
    expect(await screen.findByText("Aucun client trouvé")).toBeInTheDocument()
  })

  it("annonce l'erreur et permet de réessayer", async () => {
    let calls = 0
    fakeApi({
      ...base,
      [listKey]: () => (++calls === 1 ? new Response(null, { status: 503 }) : Response.json(page([customer()]))),
    })
    open()
    expect(await screen.findByRole("alert")).toHaveTextContent("Le serveur ne répond pas")
    await user.click(screen.getByRole("button", { name: "Réessayer" }))
    expect((await screen.findAllByText("Awa Traoré")).length).toBeGreaterThan(0)
  })
})

describe("fiche client", () => {
  const detailKey = `GET ${itemPath}`

  it("affiche coordonnées, adresses et commandes avec un lien vers la commande", async () => {
    fakeApi({ ...base, [detailKey]: () => Response.json(detail()) })
    open(`/clients/${AWA}`)

    expect(await screen.findByRole("heading", { name: "Awa Traoré" })).toBeInTheDocument()
    expect(screen.getByLabelText("Nom")).toHaveValue("Awa Traoré")
    expect(screen.getByLabelText("Adresse e-mail")).toHaveValue("awa@exemple.ci")
    expect(screen.getByLabelText("Téléphone")).toHaveAttribute("readonly")
    expect(screen.getByText("Cocody, Angré")).toBeInTheDocument()
    expect(screen.getByText(/Près de la pharmacie/)).toBeInTheDocument()
    const order = screen.getByRole("link", { name: /n° 1042/ })
    expect(order).toHaveAttribute("href", `/commandes/${ORDER_ID}`)
  })

  it("corrige le nom et l'e-mail", async () => {
    const api = fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`PUT ${itemPath}`]: async (r) => Response.json(customer({ ...(await r.json()) })),
    })
    open(`/clients/${AWA}`)
    const name = await screen.findByLabelText("Nom")
    await user.clear(name)
    await user.type(name, "Awa Koné")
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))

    await waitFor(() => expect(api.find(`PUT ${itemPath}`)).toBeDefined())
    expect(await api.find(`PUT ${itemPath}`)!.json()).toEqual({ name: "Awa Koné", email: "awa@exemple.ci" })
    expect(await screen.findByRole("heading", { name: "Awa Koné" })).toBeInTheDocument()
  })

  it("valide l'e-mail avant d'envoyer", async () => {
    const api = fakeApi({ ...base, [detailKey]: () => Response.json(detail()) })
    open(`/clients/${AWA}`)
    const email = await screen.findByLabelText("Adresse e-mail")
    await user.clear(email)
    await user.type(email, "pas-un-email")
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))

    expect(await screen.findByText("Saisissez une adresse e-mail valide.")).toBeInTheDocument()
    expect(email).toHaveAttribute("aria-invalid", "true")
    expect(api.find(`PUT ${itemPath}`)).toBeUndefined()
  })

  it("montre l'e-mail déjà pris et les champs refusés", async () => {
    let refusal = "customer.email-taken"
    fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`PUT ${itemPath}`]: () =>
        refusal === "customer.email-taken"
          ? problem(409, refusal)
          : problem(400, "customer.invalid", { fields: ["name"] }),
    })
    open(`/clients/${AWA}`)
    await screen.findByLabelText("Nom")
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))
    expect(await screen.findByText("Un autre client utilise déjà cette adresse e-mail.")).toBeInTheDocument()

    refusal = "customer.invalid"
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))
    expect(await screen.findByText(/Le nom doit faire 120 caractères au plus/)).toBeInTheDocument()
  })

  it("annonce un client déjà effacé", async () => {
    fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`PUT ${itemPath}`]: () => problem(409, "customer.erased"),
    })
    open(`/clients/${AWA}`)
    await screen.findByLabelText("Nom")
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))
    expect(await screen.findByRole("alert")).toHaveTextContent("Ce client a été effacé")
  })

  it("retire un consentement sans proposer de le donner", async () => {
    const api = fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`POST ${itemPath}/marketing-consent/revoke`]: () => Response.json(customer({ smsMarketingConsent: false })),
    })
    open(`/clients/${AWA}`)
    await screen.findByRole("heading", { name: "Awa Traoré" })

    // Seul le canal donné propose le retrait.
    expect(screen.getAllByRole("button", { name: /Retirer le consentement/ })).toHaveLength(1)
    expect(screen.getByText(/Retiré le/)).toBeInTheDocument()
    await user.click(screen.getByRole("button", { name: "Retirer le consentement SMS" }))

    await waitFor(() => expect(api.find(`POST ${itemPath}/marketing-consent/revoke`)).toBeDefined())
    expect(await api.find(`POST ${itemPath}/marketing-consent/revoke`)!.json()).toEqual({ sms: false })
    await waitFor(() => expect(screen.queryByRole("button", { name: /Retirer le consentement/ })).toBeNull())
    expect(screen.queryByRole("button", { name: /Donner|Accorder/ })).toBeNull()
  })

  it("dit quand le client n'existe pas", async () => {
    fakeApi({ ...base, [detailKey]: () => problem(404, "customer.not-found") })
    open(`/clients/${AWA}`)
    expect(await screen.findByText("Ce client n’existe pas.")).toBeInTheDocument()
  })
})

describe("actions du propriétaire", () => {
  const detailKey = `GET ${itemPath}`

  it("télécharge l'export en JSON", async () => {
    const created = vi.fn(() => "blob:export")
    vi.stubGlobal("URL", Object.assign(URL, { createObjectURL: created, revokeObjectURL: vi.fn() }))
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {})
    const api = fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`GET ${itemPath}/export`]: () =>
        Response.json({ exportedAt: "2026-12-12T10:00:00Z", customer: customer(), addresses: [], orders: [] }),
    })
    open(`/clients/${AWA}`)
    await user.click(await screen.findByRole("button", { name: "Exporter les données" }))

    await waitFor(() => expect(click).toHaveBeenCalledTimes(1))
    expect(api.find(`GET ${itemPath}/export`)).toBeDefined()
    expect(created).toHaveBeenCalledTimes(1)
    click.mockRestore()
  })

  it("refuse proprement l'export à un employé", async () => {
    fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`GET ${itemPath}/export`]: () => problem(403, "auth.forbidden"),
    })
    open(`/clients/${AWA}`)
    await user.click(await screen.findByRole("button", { name: "Exporter les données" }))
    expect(await screen.findByRole("alert")).toHaveTextContent("réservée au propriétaire")
  })

  it("efface en deux temps après avoir expliqué ce qui part et ce qui reste", async () => {
    let erased = false
    const api = fakeApi({
      ...base,
      [detailKey]: () =>
        Response.json(
          erased
            ? detail(
                customer({
                  erased: true,
                  erasedAt: "2026-12-12T10:00:00Z",
                  name: undefined,
                  phone: undefined,
                  email: undefined,
                }),
              )
            : detail(),
        ),
      [`POST ${itemPath}/erasure`]: () => {
        erased = true
        return Response.json({ customerId: AWA, erasedAt: "2026-12-12T10:00:00Z", ordersKept: 3, addressesDeleted: 1 })
      },
    })
    open(`/clients/${AWA}`)
    await user.click(await screen.findByRole("button", { name: "Effacer ce client" }))

    const dialog = await screen.findByRole("dialog")
    expect(within(dialog).getByText("Ce qui est effacé")).toBeInTheDocument()
    expect(within(dialog).getByText("Ce qui est gardé")).toBeInTheDocument()
    expect(within(dialog).getByText(/Les commandes et leurs montants/)).toBeInTheDocument()
    expect(api.find(`POST ${itemPath}/erasure`)).toBeUndefined()

    await user.click(within(dialog).getByRole("button", { name: "Continuer" }))
    expect(within(dialog).getByText("Effacer définitivement ?")).toBeInTheDocument()
    expect(api.find(`POST ${itemPath}/erasure`)).toBeUndefined()
    await user.click(within(dialog).getByRole("button", { name: "Effacer définitivement" }))

    await waitFor(() => expect(api.find(`POST ${itemPath}/erasure`)).toBeDefined())
    expect(await screen.findByText(/3 commandes gardées, 1 adresse supprimée/)).toBeInTheDocument()
    expect(await screen.findByText(/Ce client a été effacé le/)).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Effacer ce client" })).toBeNull()
    expect(screen.queryByLabelText("Nom")).toBeNull()
  })

  it("refuse l'effacement à un employé sans rien effacer", async () => {
    fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`POST ${itemPath}/erasure`]: () => problem(403, "auth.forbidden"),
    })
    open(`/clients/${AWA}`)
    await user.click(await screen.findByRole("button", { name: "Effacer ce client" }))
    const dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("button", { name: "Continuer" }))
    await user.click(within(dialog).getByRole("button", { name: "Effacer définitivement" }))

    expect(await within(dialog).findByRole("alert")).toHaveTextContent("réservée au propriétaire")
    expect(screen.getByLabelText("Nom")).toBeInTheDocument()
  })

  const reauthentication = () => problem(403, "auth.reauthentication-required")

  async function confirmErasure() {
    await user.click(await screen.findByRole("button", { name: "Effacer ce client" }))
    const dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("button", { name: "Continuer" }))
    await user.click(within(dialog).getByRole("button", { name: "Effacer définitivement" }))
  }

  it("explique qu'une commande en cours empêche l'effacement", async () => {
    fakeApi({
      ...base,
      [detailKey]: () => Response.json(detail()),
      [`POST ${itemPath}/erasure`]: () => problem(409, "customer.orders-in-progress"),
    })
    open(`/clients/${AWA}`)
    await confirmErasure()
    expect(await screen.findByRole("alert")).toHaveTextContent("n’est pas terminée")
  })

  it("demande le code puis reprend l'effacement avec la validation en deux étapes", async () => {
    let attempts = 0
    const api = fakeApi({
      ...base,
      "GET /me": () => Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID, mfaEnabled: true }),
      [detailKey]: () => Response.json(detail()),
      [`POST ${itemPath}/erasure`]: () =>
        attempts++ === 0
          ? reauthentication()
          : Response.json({ customerId: AWA, erasedAt: "2026-12-12T10:00:00Z", ordersKept: 3, addressesDeleted: 1 }),
      "POST /auth/2fa/verify": () => Response.json({ accountId: "a" }),
    })
    open(`/clients/${AWA}`)
    await confirmErasure()

    await user.type(await screen.findByLabelText("Code à 6 chiffres"), "123456")
    await user.click(screen.getByRole("button", { name: "Vérifier" }))

    await waitFor(() => expect(api.all(`POST ${itemPath}/erasure`)).toHaveLength(2))
    expect(await api.find("POST /auth/2fa/verify")!.json()).toEqual({ code: "123456" })
  })

  it("propose de se reconnecter sans validation en deux étapes", async () => {
    const api = fakeApi({
      ...base,
      "GET /me": () => Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID, mfaEnabled: false }),
      [detailKey]: () => Response.json(detail()),
      [`GET ${itemPath}/export`]: reauthentication,
      "POST /auth/logout": () => new Response(null, { status: 204 }),
    })
    open(`/clients/${AWA}`)
    await user.click(await screen.findByRole("button", { name: "Exporter les données" }))
    await user.click(await screen.findByRole("button", { name: "Se reconnecter" }))

    await waitFor(() => expect(api.find("POST /auth/logout")).toBeDefined())
    expect(api.all(`GET ${itemPath}/export`)).toHaveLength(1)
  })
})
