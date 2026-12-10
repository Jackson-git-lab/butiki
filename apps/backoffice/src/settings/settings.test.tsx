import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

type Handler = (request: Request) => Response | Promise<Response>

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"

const shop = (extra: Record<string, unknown> = {}) => ({
  id: SHOP_ID,
  slug: "chez-awa",
  name: "Chez Awa",
  status: "DRAFT",
  legalComplete: false,
  ...extra,
})

const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json({ status, code, ...extra }, { status, headers: { "Content-Type": "application/problem+json" } })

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
const me = () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID })

function renderSettings() {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/parametres"] })} />)
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe("paramètres : informations légales et publication", () => {
  it("bloque la publication tant que les informations légales manquent, puis publie", async () => {
    const api = fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: () => Response.json(shop()),
      [`GET /shops/${SHOP_ID}/legal`]: () => new Response(null, { status: 204 }),
      [`PUT /shops/${SHOP_ID}/legal`]: () => Response.json(shop({ legalComplete: true })),
      [`POST /shops/${SHOP_ID}/publish`]: () => Response.json(shop({ legalComplete: true, status: "PUBLISHED" })),
    })
    renderSettings()

    expect(await screen.findByText("À compléter avant de publier")).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Publier la boutique" })).toBeDisabled()

    await user.click(screen.getByRole("button", { name: "Enregistrer" }))
    expect(await screen.findByText("Indiquez votre nom ou celui de votre entreprise.")).toBeInTheDocument()
    expect(api.find(`PUT /shops/${SHOP_ID}/legal`)).toBeUndefined()

    await user.type(screen.getByLabelText("Nom ou raison sociale"), "Awa Koné")
    await user.type(screen.getByLabelText("Adresse complète"), "Cocody Riviera 2, Abidjan")
    await user.type(screen.getByLabelText("E-mail de contact"), "awa@example.com")
    await user.type(screen.getByLabelText("Téléphone"), "0712345678")
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))

    expect(await screen.findByText("Complètes")).toBeInTheDocument()
    expect(await api.find(`PUT /shops/${SHOP_ID}/legal`)!.json()).toMatchObject({
      sellerName: "Awa Koné",
      email: "awa@example.com",
      phone: "+2250712345678",
      taxesIncluded: true,
    })

    await user.click(screen.getByRole("button", { name: "Publier la boutique" }))
    expect(await screen.findByText(/Votre boutique est en ligne à l’adresse chez-awa\.butiki\.ci/)).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Dépublier" })).toBeEnabled()
  })

  it("montre les champs refusés par le serveur", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: () => Response.json(shop()),
      [`GET /shops/${SHOP_ID}/legal`]: () =>
        Response.json({
          sellerName: "Awa Koné",
          address: "Cocody Riviera 2, Abidjan",
          email: "awa@example.com",
          phone: "+2250712345678",
          taxesIncluded: true,
        }),
      [`PUT /shops/${SHOP_ID}/legal`]: () => problem(400, "legal.invalid", { fields: ["rccm"] }),
    })
    renderSettings()

    expect(await screen.findByLabelText("Nom ou raison sociale")).toHaveValue("Awa Koné")
    await user.type(screen.getByLabelText("Numéro RCCM"), "x".repeat(50))
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))

    expect(await screen.findByText("Ce champ est trop long.")).toBeInTheDocument()
  })

  it("propose de créer une boutique au compte qui n'en a pas", async () => {
    fakeApi({ "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"] }) })
    renderSettings()

    expect(await screen.findByRole("link", { name: "Créer ma boutique" })).toHaveAttribute(
      "href",
      "/bienvenue/boutique",
    )
  })
})
