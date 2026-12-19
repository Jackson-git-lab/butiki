import { loadWorker } from "@butiki/ui/lib/sw-test-harness"
import { describe, expect, it } from "vitest"
import source from "../public/sw.js?raw"
import { buildManifest, readableOn, safeColor } from "./pwa"
import type { PublicShop } from "./storefront"

const shop = (over: Partial<PublicShop> = {}): PublicShop =>
  ({
    slug: "chez-awa",
    name: "Chez Awa, mode et accessoires",
    country: "CI",
    published: true,
    theme: { primaryColor: "#B4231A", tagline: "Le wax qui vous va" },
    ...over,
  }) as PublicShop

describe("manifeste de la boutique", () => {
  it("porte le nom, la couleur et les icônes de la boutique, pas ceux de Butiki", () => {
    const manifest = buildManifest(shop())
    expect(manifest).toMatchObject({
      name: "Chez Awa, mode et accessoires",
      short_name: "Chez Awa, mo",
      description: "Le wax qui vous va",
      theme_color: "#b4231a",
      display: "standalone",
      start_url: "/",
      scope: "/",
      lang: "fr",
    })
    expect(manifest.icons.map((icon) => `${icon.sizes}:${icon.purpose}`)).toEqual([
      "192x192:any",
      "512x512:any",
      "512x512:maskable",
    ])
    expect(manifest.icons.every((icon) => icon.src.startsWith("/icone/"))).toBe(true)
  })

  it("suit la langue de la boutique, sans règle propre à un pays", () => {
    expect(buildManifest(shop({ country: "GM" })).lang).toBe("en")
    expect(buildManifest(shop({ country: "SN", locale: "en" })).lang).toBe("en")
    expect(buildManifest(shop({ country: "SN" })).lang).toBe("fr")
  })

  it("replie sur Butiki sans boutique, avec des champs complets", () => {
    const manifest = buildManifest(null)
    expect(manifest).toMatchObject({ name: "Butiki", theme_color: "#3a2fa8", display: "standalone", lang: "fr" })
    expect(manifest.icons.map((icon) => icon.src)).toEqual([
      "/icons/icon-192.png",
      "/icons/icon-512.png",
      "/icons/icon-maskable-512.png",
    ])
  })

  it("contient les champs requis pour l'installation", () => {
    for (const manifest of [buildManifest(shop()), buildManifest(null)]) {
      for (const key of [
        "name",
        "short_name",
        "start_url",
        "display",
        "icons",
        "theme_color",
        "background_color",
        "lang",
      ] as const) {
        expect(manifest[key], key).toBeTruthy()
      }
    }
  })

  it("refuse une couleur invalide (champ libre) au profit de celle de Butiki", () => {
    expect(safeColor("rouge")).toBe("#3a2fa8")
    expect(safeColor('#fff;"><script>')).toBe("#3a2fa8")
    expect(safeColor(undefined)).toBe("#3a2fa8")
    expect(buildManifest(shop({ theme: { primaryColor: "red" } })).theme_color).toBe("#3a2fa8")
  })

  it("choisit un texte lisible sur la couleur de la boutique", () => {
    expect(readableOn("#ffffff")).toBe("#111111")
    expect(readableOn("#ffd400")).toBe("#111111")
    expect(readableOn("#3a2fa8")).toBe("#ffffff")
  })
})

describe("service worker de la vitrine", () => {
  const ORIGIN = "https://chez-awa.butiki.test"
  const request = (path: string, init: RequestInit = {}, navigate = true) => {
    const r = new Request(new URL(path, ORIGIN), init)
    if (navigate) Object.defineProperty(r, "mode", { value: "navigate" })
    return r
  }
  const page = (body = "page") => new Response(body, { headers: { "Content-Type": "text/html" } })

  function setup(handler: (url: URL) => Response) {
    let online = true
    const calls: string[] = []
    const worker = loadWorker(source, {
      origin: ORIGIN,
      fetch: async (r) => {
        calls.push(`${r.method} ${new URL(r.url).pathname}`)
        if (!online) throw new TypeError("réseau coupé")
        return handler(new URL(r.url))
      },
    })
    return { worker, calls, setOnline: (value: boolean) => void (online = value) }
  }
  const cachedUrls = (worker: ReturnType<typeof setup>["worker"]) =>
    [...worker.caches.stores.values()].flatMap((store) => [...store.keys()].map((url) => new URL(url).pathname))

  const PRODUCT = "/produits/123e4567-e89b-12d3-a456-426614174000"

  it("sert une page produit déjà vue sans réseau, puis la rafraîchit en arrière-plan", async () => {
    let body = "v1"
    const { worker, setOnline } = setup(() => page(body))
    await worker.dispatchFetch(request(PRODUCT))
    body = "v2"
    expect(await (await worker.dispatchFetch(request(PRODUCT)))!.text()).toBe("v1")
    expect(await (await worker.dispatchFetch(request(PRODUCT)))!.text()).toBe("v2")
    setOnline(false)
    expect(await (await worker.dispatchFetch(request(PRODUCT)))!.text()).toBe("v2")
  })

  it("affiche la page hors ligne pour une page jamais vue", async () => {
    const { worker, setOnline } = setup((url) => (url.pathname === "/hors-ligne" ? page("hors-ligne") : page()))
    await worker.dispatch("install")
    setOnline(false)
    expect(await (await worker.dispatchFetch(request("/produits")))!.text()).toBe("hors-ligne")
  })

  it.each([
    "/panier",
    "/commande",
    "/commande/paiement",
    "/commande/confirmation",
    "/paiement/abc.def",
    "/suivi/" + "a".repeat(43),
    "/s/abcdefghijkl",
    "/boutique/chez-awa/panier",
  ])("ne garde jamais %s et ne le sert jamais depuis une copie", async (path) => {
    const { worker, setOnline } = setup(() => page("secret"))
    expect(await (await worker.dispatchFetch(request(path)))!.text()).toBe("secret")
    expect(cachedUrls(worker)).toEqual([])
    setOnline(false)
    const response = await worker.dispatchFetch(request(path))
    expect(response!.type).toBe("error")
  })

  it("ne touche ni aux écritures, ni aux appels d'API, ni aux requêtes d'authentification", async () => {
    const { worker, calls } = setup(() => page())
    for (const method of ["POST", "PUT", "PATCH", "DELETE"]) {
      expect(await worker.dispatchFetch(request("/panier", { method, body: "x" }))).toBeNull()
    }
    expect(await worker.dispatchFetch(request("/api/revalidate", {}, false))).toBeNull()
    expect(await worker.dispatchFetch(request(PRODUCT, { headers: { Authorization: "Bearer x" } }))).toBeNull()
    expect(await worker.dispatchFetch(request(PRODUCT, { headers: { RSC: "1" } }, false))).toBeNull()
    expect(await worker.dispatchFetch(new Request("https://autre.test/produits"))).toBeNull()
    expect(calls).toEqual([])
    expect(cachedUrls(worker)).toEqual([])
  })

  it("ne garde pas une réponse privée, redirigée ou en erreur, ni une recherche", async () => {
    const { worker } = setup((url) => {
      if (url.pathname === "/contact")
        return new Response("x", { headers: { "Content-Type": "text/html", "Cache-Control": "private, no-store" } })
      if (url.pathname === "/a-propos")
        return new Response("x", { status: 500, headers: { "Content-Type": "text/html" } })
      return page()
    })
    await worker.dispatchFetch(request("/contact"))
    await worker.dispatchFetch(request("/a-propos"))
    await worker.dispatchFetch(request("/produits?q=wax"))
    expect(cachedUrls(worker)).toEqual([])
  })

  it("garde les fichiers statiques à empreinte, cache d'abord", async () => {
    let n = 0
    const { worker } = setup(() => new Response(`js${++n}`))
    const asset = () => request("/_next/static/chunks/app-1a2b.js", {}, false)
    expect(await (await worker.dispatchFetch(asset()))!.text()).toBe("js1")
    expect(await (await worker.dispatchFetch(asset()))!.text()).toBe("js1")
  })

  it("ne prend la main qu'à la demande et nettoie les anciens caches", async () => {
    const { worker } = setup(() => page())
    await worker.caches.open("butiki-vitrine-pages-v0")
    await worker.dispatch("activate")
    expect(await worker.caches.keys()).not.toContain("butiki-vitrine-pages-v0")
    expect(worker.calls.skipWaiting).toBe(0)
    await worker.dispatch("message", { type: "SKIP_WAITING" })
    expect(worker.calls.skipWaiting).toBe(1)
  })
})
