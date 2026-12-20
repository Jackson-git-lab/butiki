import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { productUrl, shareLink, shopUrl, withCampaign } from "./share-links"
import { readableOn } from "./qr-files"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const PRODUCT_ID = "0193a8f2-7c1e-7d4a-9b1c-cccccccccccc"

type Handler = (request: Request) => Response | Promise<Response>

function fakeApi(handlers: Record<string, Handler>) {
  const keyOf = (r: Request) => `${r.method} ${new URL(r.url).pathname.replace(/^\/api/, "")}`
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      if (keyOf(request) === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      const handler = handlers[keyOf(request)]
      return handler ? handler(request) : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
}

const api = (theme: object = {}) =>
  fakeApi({
    "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID }),
    [`GET /shops/${SHOP_ID}`]: () =>
      Response.json({
        id: SHOP_ID,
        slug: "chez-awa",
        name: "Chez Awa",
        country: "CI",
        currency: "XOF",
        status: "PUBLISHED",
        theme: { primaryColor: "#0b6e4f", tagline: "Wax et accessoires", ...theme },
      }),
    [`GET /shops/${SHOP_ID}/products`]: () =>
      Response.json({
        items: [{ id: PRODUCT_ID, name: "Robe en wax", priceAmount: 15000, currency: "XOF", status: "ACTIVE" }],
        page: 0,
        size: 20,
        totalItems: 1,
        totalPages: 1,
      }),
  })

const renderAt = (path: string) =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe("liens de partage", () => {
  it("construisent les adresses de la boutique et du produit", () => {
    expect(shopUrl("chez-awa", "butiki.ci")).toBe("https://chez-awa.butiki.ci")
    expect(shopUrl("chez-awa", "localhost")).toBe("http://chez-awa.localhost")
    expect(productUrl("chez-awa", "p1", "butiki.ci")).toBe("https://chez-awa.butiki.ci/produits/p1")
    expect(withCampaign("https://chez-awa.butiki.ci", "affiche")).toBe("https://chez-awa.butiki.ci/?utm_source=affiche")
  })

  it("encodent le message et l'adresse pour WhatsApp, Facebook et SMS", () => {
    const text = "Robe & wax, 15 000 FCFA : chez Awa"
    const url = "https://chez-awa.butiki.ci/produits/p1"
    const whatsapp = shareLink("whatsapp", text, url)
    expect(whatsapp.startsWith("https://wa.me/?text=")).toBe(true)
    expect(decodeURIComponent(whatsapp.split("text=")[1]!)).toBe(`${text} ${url}?utm_source=whatsapp`)
    expect(whatsapp).not.toContain(" ")
    expect(whatsapp).not.toContain("&utm")
    const facebook = new URL(shareLink("facebook", text, url))
    expect(facebook.searchParams.get("u")).toBe(`${url}?utm_source=facebook`)
    expect(facebook.searchParams.get("quote")).toBe(text)
    expect(decodeURIComponent(shareLink("sms", text, url).split("body=")[1]!)).toContain("utm_source=sms")
  })

  it("choisissent un texte lisible sur la couleur de la boutique", () => {
    expect(readableOn("#0b6e4f")).toBe("#ffffff")
    expect(readableOn("#ffe08a")).toBe("#1d1d1f")
    expect(readableOn("pas une couleur")).toBe("#1d1d1f")
  })
})

describe("écran Partager", () => {
  it("copie le lien de la boutique et confirme", async () => {
    api()
    const writeText = vi.fn().mockResolvedValue(undefined)
    const user = userEvent.setup({ delay: null })
    Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true })
    renderAt("/partager")

    await user.click(await screen.findByRole("button", { name: "Copier le lien de Chez Awa" }))

    expect(writeText).toHaveBeenCalledWith(shopUrl("chez-awa"))
    expect(await screen.findByText("Lien copié")).toBeInTheDocument()
  })

  it("dit quand la copie est refusée", async () => {
    api()
    const user = userEvent.setup({ delay: null })
    Object.defineProperty(navigator, "clipboard", {
      value: { writeText: vi.fn().mockRejectedValue(new Error("refusé")) },
      configurable: true,
    })
    renderAt("/partager")
    await user.click(await screen.findByRole("button", { name: "Copier le lien de Chez Awa" }))
    expect(await screen.findByRole("alert")).toHaveTextContent("Copie impossible")
  })

  it("propose WhatsApp, Facebook et SMS avec le message encodé, pour la boutique et pour chaque produit", async () => {
    api()
    renderAt("/partager")

    const shopWhatsapp = await screen.findByRole("link", { name: "Partager Chez Awa sur WhatsApp" })
    expect(shopWhatsapp.getAttribute("href")).toMatch(/^https:\/\/wa\.me\/\?text=Bienvenue/)
    expect(shopWhatsapp.getAttribute("href")).toContain(encodeURIComponent("chez-awa.butiki.ci"))

    const productWhatsapp = await screen.findByRole("link", { name: "Partager Robe en wax sur WhatsApp" })
    const text = decodeURIComponent(productWhatsapp.getAttribute("href")!.split("text=")[1]!)
    expect(text).toContain("Robe en wax")
    expect(text).toContain(`/produits/${PRODUCT_ID}?utm_source=whatsapp`)
    expect(screen.getByRole("link", { name: "Partager Robe en wax sur Facebook" })).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Envoyer Robe en wax par SMS" })).toBeInTheDocument()
  })

  it("utilise la boîte de partage du système quand elle existe", async () => {
    api()
    const share = vi.fn().mockResolvedValue(undefined)
    const user = userEvent.setup({ delay: null })
    Object.defineProperty(navigator, "share", { value: share, configurable: true })
    renderAt("/partager")

    await user.click(await screen.findByRole("button", { name: "Partager Chez Awa avec une autre application" }))

    expect(share).toHaveBeenCalledWith(
      expect.objectContaining({ url: "https://chez-awa.butiki.ci/?utm_source=partage" }),
    )
    Reflect.deleteProperty(navigator, "share")
  })
})

describe("affiche imprimable", () => {
  it("montre le nom, l'invitation et un QR code vers la boutique avec la source « affiche »", async () => {
    api({ logoUrl: "https://img.test/logo.png" })
    renderAt("/partager/affiche")

    const poster = await screen.findByTestId("poster")
    expect(poster).toHaveTextContent("Chez Awa")
    expect(poster).toHaveTextContent("Scannez pour commander")
    const qr = screen.getByRole("img", { name: "QR code vers chez-awa.butiki.ci" })
    await waitFor(() => expect(qr.querySelector("svg")).not.toBeNull())
    expect(poster).toHaveAttribute("data-size", "A4")
  })

  it("passe en A5 et prépare l'impression", async () => {
    api()
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined)
    const user = userEvent.setup({ delay: null })
    renderAt("/partager/affiche")

    await user.click(await screen.findByRole("radio", { name: "A5" }))
    expect(screen.getByTestId("poster")).toHaveAttribute("data-size", "A5")
    expect([...document.querySelectorAll("style")].map((style) => style.textContent).join("")).toContain("size: A5")
    await user.click(screen.getByRole("button", { name: "Imprimer" }))
    expect(print).toHaveBeenCalled()
  })

  it("télécharge le QR code en SVG avec l'adresse de la campagne", async () => {
    api()
    const clicked: { href: string; download: string }[] = []
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (this: HTMLAnchorElement) {
      clicked.push({ href: this.href, download: this.download })
    })
    const user = userEvent.setup({ delay: null })
    renderAt("/partager/affiche")

    await user.click(await screen.findByRole("button", { name: "QR code (SVG)" }))

    await waitFor(() => expect(clicked).toHaveLength(1))
    expect(clicked[0]!.download).toBe("chez-awa-qr.svg")
    expect(clicked[0]!.href.startsWith("data:image/svg+xml")).toBe(true)
  })
})
