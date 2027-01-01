import { configure, render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const BLOCK_ID = "0193a8f2-7c1e-7d4a-9b1c-eeeeeeeeeeee"
const BLOCKS = `/shops/${SHOP_ID}/blocked-phones`
const block = { id: BLOCK_ID, phone: "+2250700000001", createdAt: "2026-12-30T10:00:00Z" }
const page = (items: unknown[]) => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  totalPages: items.length ? 1 : 0,
})

type Handler = () => Response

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
      if (keyOf(request) === "GET /me") return Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID })
      if (keyOf(request) === `GET /shops/${SHOP_ID}`) return Response.json({ id: SHOP_ID, name: "Chez Awa" })
      const handler = handlers[keyOf(request)]
      return handler ? handler() : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return { find: (key: string) => requests.find((r) => keyOf(r) === key) }
}

const open = () =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/clients/numeros-bloques"] })} />)

// Les écrans enchaînent plusieurs requêtes : on laisse de la marge aux machines chargées.
configure({ asyncUtilTimeout: 60_000 })

describe("numéros bloqués", () => {
  afterEach(() => vi.unstubAllGlobals())

  it("bloque un numéro saisi puis le débloque", async () => {
    const items: unknown[] = []
    const api = fakeApi({
      [`GET ${BLOCKS}`]: () => Response.json(page(items)),
      [`POST ${BLOCKS}`]: () => {
        items.push(block)
        return Response.json(block, { status: 201 })
      },
      [`DELETE ${BLOCKS}/${BLOCK_ID}`]: () => {
        items.length = 0
        return new Response(null, { status: 204 })
      },
    })
    open()
    const user = userEvent.setup()

    expect(await screen.findByText("Aucun numéro bloqué.")).toBeInTheDocument()
    await user.type(screen.getByLabelText("Numéro de téléphone"), "07 00 00 00 01")
    await user.click(screen.getByRole("button", { name: "Bloquer" }))

    expect(await screen.findByText("+2250700000001")).toBeInTheDocument()
    expect(await api.find(`POST ${BLOCKS}`)!.json()).toEqual({ phone: "07 00 00 00 01" })

    await user.click(screen.getByRole("button", { name: "Débloquer le +2250700000001" }))
    await waitFor(() => expect(screen.getByText("Aucun numéro bloqué.")).toBeInTheDocument())
  })

  it("explique un numéro refusé", async () => {
    fakeApi({
      [`GET ${BLOCKS}`]: () => Response.json(page([])),
      [`POST ${BLOCKS}`]: () => Response.json({ status: 400, code: "blocked-phone.invalid" }, { status: 400 }),
    })
    open()
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText("Numéro de téléphone"), "12")
    await user.click(screen.getByRole("button", { name: "Bloquer" }))

    expect(await screen.findByText("Saisissez un numéro valide, avec l’indicatif du pays.")).toBeInTheDocument()
  })
})
