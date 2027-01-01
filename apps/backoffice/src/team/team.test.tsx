import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { reloadAt } from "./reload"

vi.mock("./reload", () => ({ reloadAt: vi.fn() }))

type Handler = (request: Request) => Response | Promise<Response>

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const OTHER_ID = "0193a8f2-7c1e-7d4a-9b1c-bbbbbbbbbbbb"

const problem = (status: number, code: string) =>
  Response.json({ status, code }, { status, headers: { "Content-Type": "application/problem+json" } })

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
      return handler ? handler(request) : problem(401, "auth.required")
    }),
  )
  return { find: (key: string) => requests.find((r) => keyOf(r) === key) }
}

const user = userEvent.setup({ delay: null })

const owner = () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID })
const employee = (shopPermissions: string[]) => () =>
  Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_STAFF"], shopId: SHOP_ID, shopPermissions })

const shopResponse = () => Response.json({ id: SHOP_ID, name: "Chez Awa", status: "DRAFT", legalComplete: false })

const subscription = (teamIncluded: boolean) => () =>
  Response.json({
    status: "ACTIVE",
    planCode: "PRO",
    planName: "Pro",
    paymentAvailable: false,
    publishable: true,
    teamIncluded,
    quotas: { products: { used: 1, max: 500 }, maxStaff: 3 },
  })

const settingsApi = (handlers: Record<string, Handler>) => ({
  "GET /me": owner,
  [`GET /shops/${SHOP_ID}`]: shopResponse,
  [`GET /shops/${SHOP_ID}/legal`]: () => new Response(null, { status: 204 }),
  ...handlers,
})

const member = { accountId: "m1", displayName: "Moussa", profile: "SELLER", since: "2026-12-01T00:00:00Z" }

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<RouterProvider router={router} />)
  return router
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.mocked(reloadAt).mockClear()
  sessionStorage.clear()
})

describe("équipe dans les paramètres", () => {
  it("reste absente sans offre ni employé", async () => {
    const api = fakeApi(
      settingsApi({
        [`GET /shops/${SHOP_ID}/team`]: () => Response.json({ members: [], invitations: [] }),
        [`GET /shops/${SHOP_ID}/subscription`]: subscription(false),
      }),
    )
    renderAt("/parametres")

    await waitFor(() => expect(api.find(`GET /shops/${SHOP_ID}/team`)).toBeDefined())
    expect(await screen.findByText("Fermer la boutique", { selector: "button" })).toBeInTheDocument()
    expect(screen.queryByRole("heading", { name: "Équipe" })).not.toBeInTheDocument()
  })

  it("invite par e-mail et montre le lien une fois", async () => {
    const api = fakeApi(
      settingsApi({
        [`GET /shops/${SHOP_ID}/team`]: () => Response.json({ members: [], invitations: [] }),
        [`GET /shops/${SHOP_ID}/subscription`]: subscription(true),
        [`POST /shops/${SHOP_ID}/team-invitations`]: () =>
          Response.json(
            {
              invitationId: "i",
              link: "https://pro.test/invitation#jeton",
              expiresAt: "2027-01-07T00:00:00Z",
              emailed: true,
            },
            { status: 201 },
          ),
      }),
    )
    renderAt("/parametres")

    await user.click(await screen.findByRole("button", { name: "Inviter une personne" }))
    await user.type(screen.getByLabelText("Nom"), "Awa")
    await user.type(screen.getByLabelText("Adresse e-mail ou numéro de téléphone"), "awa@example.com")
    await user.click(screen.getByRole("button", { name: "Créer l’invitation" }))

    expect(await screen.findByDisplayValue("https://pro.test/invitation#jeton")).toBeInTheDocument()
    expect(await api.find(`POST /shops/${SHOP_ID}/team-invitations`)!.json()).toEqual({
      email: "awa@example.com",
      displayName: "Awa",
      profile: "SELLER",
    })
  })

  it("dit pourquoi une invitation est refusée", async () => {
    fakeApi(
      settingsApi({
        [`GET /shops/${SHOP_ID}/team`]: () => Response.json({ members: [], invitations: [] }),
        [`GET /shops/${SHOP_ID}/subscription`]: subscription(true),
        [`POST /shops/${SHOP_ID}/team-invitations`]: () => problem(409, "team.limit-reached"),
      }),
    )
    renderAt("/parametres")

    await user.click(await screen.findByRole("button", { name: "Inviter une personne" }))
    await user.type(screen.getByLabelText("Nom"), "Awa")
    await user.type(screen.getByLabelText("Adresse e-mail ou numéro de téléphone"), "awa@example.com")
    await user.click(screen.getByRole("button", { name: "Créer l’invitation" }))

    expect(await screen.findByText("Toutes les places de votre offre sont prises.")).toBeInTheDocument()
  })

  it("permet de retirer un employé même sans offre, après confirmation", async () => {
    const api = fakeApi(
      settingsApi({
        [`GET /shops/${SHOP_ID}/team`]: () => Response.json({ members: [member], invitations: [] }),
        [`GET /shops/${SHOP_ID}/subscription`]: subscription(false),
        [`DELETE /shops/${SHOP_ID}/team/members/m1`]: () => Response.json({ immediate: false }),
      }),
    )
    renderAt("/parametres")

    await user.click(await screen.findByRole("button", { name: "Retirer" }))
    expect(api.find(`DELETE /shops/${SHOP_ID}/team/members/m1`)).toBeUndefined()
    await user.click(screen.getByRole("button", { name: "Retirer de l’équipe" }))

    expect(await screen.findByText("Accès coupé dans 5 minutes au plus.")).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Inviter une personne" })).not.toBeInTheDocument()
  })
})

describe("menu d’un employé", () => {
  it("suit ses permissions et ouvre sa première page", async () => {
    const api = fakeApi({ "GET /me": employee(["ORDERS"]), [`GET /shops/${SHOP_ID}`]: shopResponse })
    const router = renderAt("/")

    await waitFor(() => expect(router.state.location.pathname).toBe("/commandes"))
    const nav = await screen.findByRole("banner")
    expect(nav).toHaveTextContent("Commandes")
    expect(nav).not.toHaveTextContent("Paramètres")
    expect(nav).not.toHaveTextContent("Produits")
    expect(api.find(`GET /shops/${SHOP_ID}/subscription`)).toBeUndefined()
  })

  it("propose de changer de boutique à partir de deux", async () => {
    const api = fakeApi({
      "GET /me": employee(["ORDERS"]),
      "GET /me/shops": () =>
        Response.json([
          { shopId: OTHER_ID, role: "SHOP_OWNER" },
          { shopId: SHOP_ID, role: "SHOP_STAFF", shopName: "Chez Awa" },
        ]),
      "POST /auth/shop": () => Response.json({ accountId: "a" }),
    })
    renderAt("/commandes")

    await user.selectOptions(await screen.findByLabelText("Boutique affichée"), OTHER_ID)

    await waitFor(() => expect(reloadAt).toHaveBeenCalledWith("/"))
    expect(await api.find("POST /auth/shop")!.json()).toEqual({ shopId: OTHER_ID })
  })
})

describe("lien d’invitation", () => {
  const preview = () =>
    Response.json({ shopName: "Chez Awa", profile: "SELLER", contact: "a***@example.com", expiresAt: "2027-01-07" })

  it("retire le jeton de l’adresse, accepte puis passe sur la boutique", async () => {
    const api = fakeApi({
      "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"] }),
      "POST /auth/invitations/preview": preview,
      "POST /me/invitations/accept": () => Response.json({ shopId: SHOP_ID }),
      "POST /auth/shop": () => Response.json({ accountId: "a" }),
    })
    const router = renderAt("/invitation#jeton-secret")

    await user.click(await screen.findByRole("button", { name: "Accepter l’invitation" }))

    await waitFor(() => expect(reloadAt).toHaveBeenCalledWith("/"))
    expect(router.state.location.hash).toBe("")
    expect(await api.find("POST /me/invitations/accept")!.json()).toEqual({ token: "jeton-secret" })
    expect(await api.find("POST /auth/shop")!.json()).toEqual({ shopId: SHOP_ID })
    expect(sessionStorage.length).toBe(0)
  })

  it("explique un compte qui n’est pas le destinataire", async () => {
    fakeApi({
      "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"] }),
      "POST /auth/invitations/preview": preview,
      "POST /me/invitations/accept": () => problem(403, "invitation.wrong-account"),
    })
    renderAt("/invitation#jeton")

    await user.click(await screen.findByRole("button", { name: "Accepter l’invitation" }))

    expect(await screen.findByText(/destinée à une autre adresse/)).toBeInTheDocument()
  })

  it("dit qu’un lien utilisé ou expiré ne fonctionne plus", async () => {
    fakeApi({ "POST /auth/invitations/preview": () => problem(404, "invitation.unknown") })
    renderAt("/invitation#vieux")

    expect(await screen.findByRole("alert")).toHaveTextContent("Ce lien ne fonctionne plus")
  })
})

describe("en-tête", () => {
  it("propose de se déconnecter à une personne connectée", async () => {
    const api = fakeApi({
      "GET /me": owner,
      "POST /auth/logout": () => new Response(null, { status: 204 }),
    })
    const router = createMemoryRouter(routes, { initialEntries: ["/securite"] })
    render(<RouterProvider router={router} />)

    await user.click(await screen.findByRole("button", { name: "Se déconnecter" }))

    await waitFor(() => expect(router.state.location.pathname).toBe("/connexion"))
    expect(api.find("POST /auth/logout")).toBeDefined()
  })
})

describe("employé sans statistiques", () => {
  it("va à sa première page sans demander le tableau de bord", async () => {
    const api = fakeApi({ "GET /me": employee(["ORDERS"]) })
    const router = createMemoryRouter(routes, { initialEntries: ["/"] })
    render(<RouterProvider router={router} />)

    await waitFor(() => expect(router.state.location.pathname).toBe("/commandes"))
    expect(api.find(`GET /shops/${SHOP_ID}/dashboard`)).toBeUndefined()
    expect(api.find(`GET /shops/${SHOP_ID}`)).toBeDefined()
  })
})

describe("menu de l'en-tête", () => {
  it("s'ouvre au bouton et se referme au choix d'une page", async () => {
    fakeApi({ "GET /me": owner })
    render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/securite"] })} />)
    const menu = await screen.findByRole("button", { name: "Menu" })
    expect(menu).toHaveAttribute("aria-expanded", "false")

    await user.click(menu)
    expect(menu).toHaveAttribute("aria-expanded", "true")

    await user.click(screen.getByRole("link", { name: "Commandes" }))
    expect(menu).toHaveAttribute("aria-expanded", "false")
  })
})
