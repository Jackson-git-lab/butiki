import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { largestUrl, uploadImage, UploadError } from "../media/upload"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const MEDIA_ID = "0193a8f2-7c1e-7d4a-9b1c-bbbbbbbbbbbb"

const shop = (extra: Record<string, unknown> = {}) => ({
  id: SHOP_ID,
  slug: "chez-awa",
  name: "Chez Awa",
  status: "DRAFT",
  template: "GENERAL",
  theme: { revision: 1, primaryColor: "#3a2fa8" },
  ...extra,
})

type Handler = (request: Request) => Response | Promise<Response>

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
      return handler ? handler(request) : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return { find: (key: string) => requests.find((r) => keyOf(r) === key) }
}

/** Le stockage S3 : reçoit le PUT et annonce la progression. */
class FakeXhr {
  static sent: { url: string; headers: Record<string, string> }[] = []
  upload: { onprogress?: (e: { lengthComputable: boolean; loaded: number; total: number }) => void } = {}
  status = 200
  onload?: () => void
  onerror?: () => void
  onabort?: () => void
  private url = ""
  private headers: Record<string, string> = {}
  open(_method: string, url: string) {
    this.url = url
  }
  setRequestHeader(name: string, value: string) {
    this.headers[name] = value
  }
  send() {
    FakeXhr.sent.push({ url: this.url, headers: this.headers })
    this.upload.onprogress?.({ lengthComputable: true, loaded: 5, total: 10 })
    queueMicrotask(() => this.onload?.())
  }
  abort() {
    this.onabort?.()
  }
}

const user = userEvent.setup({ delay: null })
const me = () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID })

afterEach(() => {
  vi.unstubAllGlobals()
  FakeXhr.sent = []
})

describe("apparence de la boutique", () => {
  it("met à jour l'aperçu en direct puis enregistre le thème", async () => {
    const api = fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: () => Response.json(shop()),
      [`PUT /shops/${SHOP_ID}/theme`]: async (r) => {
        const body = await r.json()
        return Response.json(shop({ template: body.template, theme: { ...body.theme, revision: 2 } }))
      },
    })
    render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/apparence"] })} />)

    const tagline = await screen.findByLabelText("Phrase d’accueil")
    await user.type(tagline, "Pagnes faits main")
    expect(screen.getByText("17 / 120")).toBeInTheDocument()
    await user.click(screen.getByRole("radio", { name: /Élégance/ }))
    await user.click(screen.getByRole("radio", { name: "Vert canard" }))
    await user.type(screen.getByLabelText("Adresse"), "Cocody")

    await user.click(screen.getByRole("button", { name: "Enregistrer" }))
    await waitFor(() => expect(api.find(`PUT /shops/${SHOP_ID}/theme`)).toBeDefined())

    const body = await api.find(`PUT /shops/${SHOP_ID}/theme`)!.json()
    expect(body).toEqual({
      template: "FASHION",
      theme: {
        primaryColor: "#0f766e",
        tagline: "Pagnes faits main",
        about: "",
        contact: { phone: "", address: "Cocody", hours: "" },
      },
    })
  })

  it("signale les champs refusés par le serveur", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: () => Response.json(shop()),
      [`PUT /shops/${SHOP_ID}/theme`]: () =>
        Response.json(
          { status: 400, code: "theme.invalid", fields: ["contact.phone"] },
          { status: 400, headers: { "Content-Type": "application/problem+json" } },
        ),
    })
    render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/apparence"] })} />)

    await user.type(await screen.findByLabelText("Téléphone et WhatsApp"), "abc")
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))

    expect(await screen.findByText("Valeur refusée, vérifiez ce champ.")).toBeInTheDocument()
  })
})

describe("envoi d'une image", () => {
  const file = (type = "image/png", size = 10) => new File([new Uint8Array(size)], "logo.png", { type })

  it("refuse avant l'envoi un mauvais format ou un fichier trop lourd", async () => {
    await expect(uploadImage(SHOP_ID, file("image/gif"))).rejects.toEqual(new UploadError("type"))
    await expect(uploadImage(SHOP_ID, file("image/png", 11 * 1024 * 1024))).rejects.toEqual(new UploadError("size"))
  })

  it("envoie au stockage avec progression, puis attend les tailles", async () => {
    vi.stubGlobal("XMLHttpRequest", FakeXhr)
    let reads = 0
    const ready = {
      id: MEDIA_ID,
      status: "READY",
      sizes: [
        { width: 320, url: "https://img.test/320.webp" },
        { width: 640, url: "https://img.test/640.webp" },
      ],
    }
    fakeApi({
      [`POST /shops/${SHOP_ID}/media`]: () =>
        Response.json(
          { mediaId: MEDIA_ID, uploadUrl: "https://s3.test/put", headers: { "Content-Type": "image/png" } },
          { status: 201 },
        ),
      [`POST /shops/${SHOP_ID}/media/${MEDIA_ID}/complete`]: () =>
        Response.json({ id: MEDIA_ID, status: "PROCESSING" }, { status: 202 }),
      [`GET /shops/${SHOP_ID}/media/${MEDIA_ID}`]: () =>
        Response.json(++reads < 2 ? { id: MEDIA_ID, status: "PROCESSING" } : ready),
    })
    const progress: number[] = []

    const media = await uploadImage(SHOP_ID, file(), { onProgress: (r) => progress.push(r), pollMs: 1 })

    expect(FakeXhr.sent).toEqual([{ url: "https://s3.test/put", headers: { "Content-Type": "image/png" } }])
    expect(progress).toEqual([0.5])
    expect(reads).toBe(2)
    expect(largestUrl(media)).toBe("https://img.test/640.webp")
  })
})
