import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const DOMAINS = `/shops/${SHOP_ID}/domains`

const pending = {
  id: "0193a8f2-7c1e-7d4a-9b1c-cccccccccccc",
  host: "www.chez-awa.com",
  primary: true,
  status: "PENDING",
  txtName: "_butiki.www.chez-awa.com",
  txtValue: "butiki-verification=jeton",
  problems: [],
}

const domains = (extra: Record<string, unknown> = {}) => ({
  available: true,
  cnameTarget: "boutiques.butiki.ci",
  addresses: [],
  domains: [],
  ...extra,
})

function fakeApi(list: () => Response, add?: (body: unknown) => Response) {
  const added: unknown[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const path = new URL(request.url).pathname.replace(/^\/api/, "")
      if (path === "/auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      if (path === "/me") return Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID })
      if (path === `/shops/${SHOP_ID}`) {
        return Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT", theme: {} })
      }
      if (path === DOMAINS && request.method === "GET") return list()
      if (path === DOMAINS && add) {
        const body = await request.json()
        added.push(body)
        return add(body)
      }
      return Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return added
}

const user = userEvent.setup({ delay: null })
const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/apparence"] })} />)

afterEach(() => vi.unstubAllGlobals())

describe("apparence : votre domaine", () => {
  it("ajoute un domaine et montre les enregistrements à créer", async () => {
    const added = fakeApi(
      () => Response.json(domains()),
      () => Response.json(domains({ domains: [pending] }), { status: 201 }),
    )
    open()

    await user.type(await screen.findByLabelText("Domaine"), "www.chez-awa.com")
    await user.click(screen.getByRole("button", { name: "Ajouter le domaine" }))

    expect(await screen.findByText("butiki-verification=jeton")).toBeInTheDocument()
    expect(screen.getByText("boutiques.butiki.ci")).toBeInTheDocument()
    expect(screen.getByText("À configurer")).toBeInTheDocument()
    expect(added).toEqual([{ host: "www.chez-awa.com" }])
  })

  it("propose les offres à qui n'a pas la fonction", async () => {
    fakeApi(() => Response.json(domains({ available: false })))
    open()

    expect(await screen.findByRole("link", { name: "Voir les offres" })).toBeInTheDocument()
    expect(screen.queryByLabelText("Domaine")).not.toBeInTheDocument()
  })
})
