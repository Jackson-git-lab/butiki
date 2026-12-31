import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const SALES = `/shops/${SHOP_ID}/exports/sales.csv`

const problem = (status: number, code: string) =>
  Response.json({ status, code }, { status, headers: { "Content-Type": "application/problem+json" } })

function fakeApi(exportResponse: () => Response) {
  const exports: URL[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const url = new URL(request.url)
      const path = url.pathname.replace(/^\/api/, "")
      if (path === "/me") return Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID })
      if (path === `/shops/${SHOP_ID}`) {
        return Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT" })
      }
      if (path === `/shops/${SHOP_ID}/legal`) return new Response(null, { status: 204 })
      if (path === SALES) {
        exports.push(url)
        return exportResponse()
      }
      return problem(401, "auth.required")
    }),
  )
  return exports
}

const user = userEvent.setup({ delay: null })

async function download() {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/parametres"] })} />)
  await user.click(await screen.findByRole("button", { name: "Télécharger les ventes" }))
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe("paramètres : export comptable", () => {
  it("télécharge les ventes de la période dans la langue affichée", async () => {
    const exports = fakeApi(() => new Response("Date;Vente", { headers: { "Content-Type": "text/csv" } }))
    URL.createObjectURL = vi.fn(() => "blob:export")
    URL.revokeObjectURL = vi.fn()
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {})

    await download()

    await vi.waitFor(() => expect(click).toHaveBeenCalled())
    const query = exports[0]!.searchParams
    expect(query.get("from")).toMatch(/^\d{4}-\d{2}-01$/)
    expect(query.get("to")).toMatch(/^\d{4}-\d{2}-\d{2}$/)
    expect(query.get("lang")).toBe("fr")
  })

  it("explique qu’une offre sans export comptable le refuse", async () => {
    fakeApi(() => problem(403, "plan.feature-unavailable"))

    await download()

    expect(await screen.findByText("Votre offre ne comprend pas l’export comptable.")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Voir les offres" })).toHaveAttribute("href", "/offres")
  })

  it("demande de confirmer son identité quand la connexion est trop ancienne", async () => {
    fakeApi(() => problem(403, "auth.reauthentication-required"))

    await download()

    expect(await screen.findByRole("dialog")).toBeInTheDocument()
  })
})
