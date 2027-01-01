import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { afterEach, describe, expect, it, vi } from "vitest"
import { AdsPanel } from "./ads-panel"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"

const ad = (id: string, title: string, extra: Record<string, unknown> = {}) => ({
  id,
  kind: "SLIDE",
  mediaId: "m1",
  imageUrl: "https://img.test/640.webp",
  title,
  tone: "DARK",
  targetType: "COLLECTION",
  active: true,
  expired: false,
  version: 2,
  ...extra,
})

function fakeApi(ads: unknown[]) {
  const requests: Request[] = []
  const keyOf = (r: Request) => `${r.method} ${new URL(r.url).pathname.replace(/^\/api/, "")}`
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      requests.push(request.clone())
      const key = keyOf(request)
      if (key === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      if (key === `GET /shops/${SHOP_ID}/categories`) return Response.json([])
      if (key === `GET /shops/${SHOP_ID}/products`) return Response.json({ items: [] })
      if (request.method === "DELETE") return new Response(null, { status: 204 })
      return Response.json({ ads, ticker: ["Bienvenue"] })
    }),
  )
  return { find: (key: string) => requests.find((r) => keyOf(r) === key) }
}

const user = userEvent.setup({ delay: null })

afterEach(() => vi.unstubAllGlobals())

describe("publicités de la boutique", () => {
  it("masque une bannière avec sa version, et change l'ordre", async () => {
    const api = fakeApi([ad("a1", "Soldes"), ad("a2", "Nouveautés")])
    render(<AdsPanel shopId={SHOP_ID} />)

    await user.click(await screen.findByRole("button", { name: /Masquer .*Soldes/ }))
    await waitFor(() => expect(api.find(`PUT /shops/${SHOP_ID}/ads/a1`)).toBeDefined())
    const update = api.find(`PUT /shops/${SHOP_ID}/ads/a1`)!
    expect(update.headers.get("If-Match")).toBe('"2"')
    expect((await update.json()).active).toBe(false)

    await user.click(screen.getByRole("button", { name: /Descendre .*Soldes/ }))
    await waitFor(() => expect(api.find(`PUT /shops/${SHOP_ID}/ads/order`)).toBeDefined())
    expect(await api.find(`PUT /shops/${SHOP_ID}/ads/order`)!.json()).toEqual({ kind: "SLIDE", ids: ["a2", "a1"] })
  })

  it("demande confirmation avant de supprimer", async () => {
    const api = fakeApi([ad("a1", "Soldes")])
    render(<AdsPanel shopId={SHOP_ID} />)

    await user.click(await screen.findByRole("button", { name: /Supprimer .*Soldes/ }))
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Supprimer" }))

    await waitFor(() => expect(api.find(`DELETE /shops/${SHOP_ID}/ads/a1`)).toBeDefined())
  })

  it("ajoute un message au bandeau et réclame une image pour une nouvelle bannière", async () => {
    const api = fakeApi([])
    render(<AdsPanel shopId={SHOP_ID} />)

    await user.type(await screen.findByLabelText("Nouveau message"), "Ouvert le dimanche")
    await user.click(screen.getByRole("button", { name: "Ajouter" }))
    await waitFor(() => expect(api.find(`PUT /shops/${SHOP_ID}/ads/settings`)).toBeDefined())
    expect(await api.find(`PUT /shops/${SHOP_ID}/ads/settings`)!.json()).toEqual({
      ticker: ["Bienvenue", "Ouvert le dimanche"],
    })

    await user.click(screen.getByRole("button", { name: "Ajouter une bannière" }))
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))
    expect(screen.getByText("Ajoutez une image.")).toBeInTheDocument()
    expect(screen.getByText("Donnez un titre.")).toBeInTheDocument()
    expect(api.find(`POST /shops/${SHOP_ID}/ads`)).toBeUndefined()
  })
})
