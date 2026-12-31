import { loadWorker, type LoadedWorker } from "@butiki/ui/lib/sw-test-harness"
import { afterEach, describe, expect, it, vi } from "vitest"
import manifestSource from "../public/manifest.webmanifest?raw"
import source from "../public/sw.js?raw"
import { guardedFetch } from "./api"

const ORIGIN = "https://app.butiki.test"
const html = (assets = "/assets/index-abc.js") =>
  new Response(`<html><script type="module" src="${assets}"></script></html>`, {
    headers: { "Content-Type": "text/html; charset=utf-8" },
  })

function setup(handler: (url: URL, request: Request) => Response | Promise<Response>) {
  const calls: string[] = []
  const worker = loadWorker(source, {
    origin: ORIGIN,
    fetch: async (request) => {
      calls.push(`${request.method} ${request.url}`)
      return handler(new URL(request.url), request)
    },
  })
  return { worker, calls }
}

const get = (url: string, init: RequestInit = {}) => new Request(new URL(url, ORIGIN), init)
const navigation = (url: string) => {
  const request = get(url)
  Object.defineProperty(request, "mode", { value: "navigate" })
  return request
}

async function cachedUrls(worker: LoadedWorker) {
  return [...worker.caches.stores.values()].flatMap((store) => [...store.keys()])
}

describe("service worker du back-office", () => {
  it("garde la page d'accueil et ses fichiers, puis ouvre n'importe quel écran sans réseau", async () => {
    let online = true
    const { worker } = setup((url) => {
      if (!online) throw new TypeError("réseau coupé")
      if (url.pathname.startsWith("/assets/")) return new Response("js", { status: 200 })
      return html()
    })
    await worker.dispatchFetch(navigation("/commandes"))
    online = false
    const offline = await worker.dispatchFetch(navigation("/produits/42"))
    expect(await offline!.text()).toContain("/assets/index-abc.js")
    expect(await cachedUrls(worker)).toContain(`${ORIGIN}/assets/index-abc.js`)
  })

  it("affiche la page hors ligne si aucune copie n'existe", async () => {
    const { worker } = setup((url) => {
      if (url.pathname === "/offline.html") return new Response("hors ligne")
      throw new TypeError("réseau coupé")
    })
    await worker.dispatch("install")
    const response = await worker.dispatchFetch(navigation("/"))
    expect(await response!.text()).toBe("hors ligne")
  })

  it("sert la dernière liste de commandes lue quand le réseau tombe", async () => {
    let online = true
    const { worker } = setup(() => {
      if (!online) throw new TypeError("réseau coupé")
      return Response.json({ items: [{ id: "c1" }] })
    })
    const request = () => get("/api/shops/s1/orders?status=PAID&page=0")
    await worker.dispatchFetch(request())
    online = false
    const offline = await worker.dispatchFetch(request())
    expect(await offline!.json()).toEqual({ items: [{ id: "c1" }] })
  })

  it("préfère toujours le réseau quand il répond", async () => {
    let version = 1
    const { worker } = setup(() => Response.json({ version }))
    await worker.dispatchFetch(get("/api/shops/s1/products"))
    version = 2
    const response = await worker.dispatchFetch(get("/api/shops/s1/products"))
    expect(await response!.json()).toEqual({ version: 2 })
  })

  it.each([
    ["authentification", "/api/auth/csrf"],
    ["renouvellement de session", "/api/auth/refresh"],
    ["compte de paiement", "/api/shops/s1/payment-account"],
    ["export du compte", "/api/me/export"],
    ["export des commandes", "/api/orders/mine/export"],
    ["export des paiements", "/api/payments/mine/export"],
    ["remboursements", "/api/shops/s1/refunds"],
    ["factures", "/api/shops/s1/invoices"],
    ["abonnement", "/api/shops/s1/subscription"],
    ["commande, sous-ressource", "/api/shops/s1/orders/o1/refunds"],
  ])("ne garde jamais : %s", async (_name, path) => {
    const { worker } = setup(() => Response.json({ secret: true }))
    const response = await worker.dispatchFetch(get(path))
    expect(response).toBeNull()
    expect(await cachedUrls(worker)).toEqual([])
  })

  it("n'intercepte aucune écriture et ne la met pas en file d'attente", async () => {
    const { worker, calls } = setup(() => Response.json({}))
    for (const method of ["POST", "PUT", "PATCH", "DELETE"]) {
      expect(await worker.dispatchFetch(get("/api/shops/s1/orders/o1/refunds", { method, body: "{}" }))).toBeNull()
    }
    expect(calls).toEqual([])
    expect(await cachedUrls(worker)).toEqual([])
  })

  it("ne garde pas une réponse interdite à la mise en cache", async () => {
    const { worker } = setup(() => Response.json({}, { headers: { "Cache-Control": "no-store" } }))
    await worker.dispatchFetch(get("/api/shops/s1/orders"))
    expect(await cachedUrls(worker)).toEqual([])
  })

  it("vide les données gardées quand la session change ou expire", async () => {
    let status = 200
    const { worker } = setup(() => Response.json({}, { status }))
    await worker.dispatchFetch(get("/api/me"))
    expect(await cachedUrls(worker)).toHaveLength(1)
    await worker.dispatchFetch(get("/api/auth/otp/verify", { method: "POST", body: "{}" }))
    expect(await cachedUrls(worker)).toEqual([])

    await worker.dispatchFetch(get("/api/me"))
    await worker.dispatchFetch(get("/api/auth/2fa/verify", { method: "POST", body: "{}" }))
    expect(await cachedUrls(worker)).toEqual([])

    await worker.dispatchFetch(get("/api/me"))
    status = 401
    await worker.dispatchFetch(get("/api/me"))
    expect(await cachedUrls(worker)).toEqual([])

    status = 200
    await worker.dispatchFetch(get("/api/me"))
    await worker.dispatch("message", { type: "CLEAR_DATA" })
    expect(await cachedUrls(worker)).toEqual([])
  })

  it("ne prend la main qu'à la demande et supprime les anciens caches", async () => {
    const { worker } = setup(() => new Response("ok"))
    await worker.caches.open("butiki-bo-shell-v0")
    await worker.dispatch("activate")
    expect(await worker.caches.keys()).not.toContain("butiki-bo-shell-v0")
    expect(worker.calls.skipWaiting).toBe(0)
    await worker.dispatch("message", { type: "SKIP_WAITING" })
    expect(worker.calls.skipWaiting).toBe(1)
  })
})

describe("manifest", () => {
  const manifest = JSON.parse(manifestSource) as Record<string, unknown> & {
    icons: { src: string; sizes: string; purpose: string }[]
  }

  it("contient les champs requis pour l'installation", () => {
    for (const key of [
      "name",
      "short_name",
      "start_url",
      "scope",
      "display",
      "lang",
      "theme_color",
      "background_color",
    ]) {
      expect(manifest[key], key).toBeTruthy()
    }
    expect(manifest.display).toBe("standalone")
    expect(manifest.lang).toBe("fr")
    expect(manifest.theme_color).toMatch(/^#[0-9a-f]{6}$/i)
    expect(String(manifest.start_url).startsWith("/")).toBe(true)
  })

  it("déclare des icônes 192, 512 et maskable", () => {
    const sizes = manifest.icons.map((icon) => `${icon.sizes}:${icon.purpose}`)
    expect(sizes).toEqual(expect.arrayContaining(["192x192:any", "512x512:any", "512x512:maskable"]))
  })
})

describe("écritures hors connexion", () => {
  afterEach(() => vi.restoreAllMocks())

  it("refuse une écriture quand le navigateur est hors ligne, sans l'envoyer", async () => {
    vi.spyOn(navigator, "onLine", "get").mockReturnValue(false)
    const send = vi.fn(async () => new Response("{}"))
    await expect(guardedFetch(new Request("https://x.test/a", { method: "POST" }), send)).rejects.toThrow(TypeError)
    expect(send).not.toHaveBeenCalled()
  })

  it("laisse passer les lectures hors ligne et les écritures en ligne", async () => {
    const send = vi.fn(async () => new Response("{}"))
    vi.spyOn(navigator, "onLine", "get").mockReturnValue(false)
    await guardedFetch(new Request("https://x.test/a"), send)
    vi.spyOn(navigator, "onLine", "get").mockReturnValue(true)
    await guardedFetch(new Request("https://x.test/a", { method: "POST" }), send)
    expect(send).toHaveBeenCalledTimes(2)
  })
})
