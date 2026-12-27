import { configure, render, screen, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { CUSTOMER_TEMPLATES, MERCHANT_TEMPLATES, preview } from "./templates"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"

const answers: Record<string, unknown> = {
  "/me": { accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID },
  [`/shops/${SHOP_ID}`]: { id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", country: "UG", currency: "UGX" },
  [`/shops/${SHOP_ID}/sms-subscribers`]: { count: 2 },
}

// Les écrans enchaînent plusieurs requêtes : on laisse de la marge aux machines chargées.
configure({ asyncUtilTimeout: 60_000 })
afterEach(() => vi.unstubAllGlobals())

describe("écran Messages", () => {
  it("lit chaque gabarit affiché dans les deux langues, sans variable oubliée", () => {
    const variables = {
      shopName: "Chez Awa",
      orderNumber: "1049",
      total: "17 000",
      trackingUrl: "t",
      ordersUrl: "o",
      paymentsUrl: "p",
    }
    for (const template of [...CUSTOMER_TEMPLATES, ...MERCHANT_TEMPLATES]) {
      for (const locale of ["fr", "en"] as const) {
        expect(preview(template, locale, variables), `${template}/${locale}`).not.toContain("{{")
      }
    }
  })

  it("montre les messages de la boutique, l'audience des offres et la mention STOP", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (request: Request) => {
        const body = answers[new URL(request.url).pathname.replace(/^\/api/, "")]
        return body ? Response.json(body) : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
      }),
    )
    render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/messages"] })} />)

    expect(await screen.findByText("2 clients ont accepté les offres.")).toBeInTheDocument()
    expect(screen.getByText(/Chez Awa : commande 1049 enregistrée/)).toBeInTheDocument()
    expect(screen.getByText(/STOP\s: chez-awa\.butiki\.ci\/stop\//)).toBeInTheDocument()
    expect(screen.queryByRole("switch")).not.toBeInTheDocument()

    const languages = screen.getByRole("radiogroup", { name: "Langue du message" })
    await userEvent.setup({ delay: null }).click(within(languages).getByText("English"))
    expect(screen.getByText(/Chez Awa: order 1049 received/)).toBeInTheDocument()
  })
})
