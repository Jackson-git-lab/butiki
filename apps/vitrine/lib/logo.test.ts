// @vitest-environment node
import sharp from "sharp"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { fetchLogo } from "./logo"

const LOGO = "https://media.butiki.test/shops/a/media/b/v1/320.png"
const png = (body: BodyInit = new Uint8Array([1, 2, 3]), headers: Record<string, string> = {}) =>
  new Response(body, { headers: { "Content-Type": "image/png", ...headers } })

describe("fetchLogo", () => {
  const fetcher = vi.fn<typeof fetch>()

  beforeEach(() => {
    vi.stubEnv("MEDIA_PUBLIC_URL", "https://media.butiki.test/")
    vi.stubGlobal("fetch", fetcher)
    fetcher.mockResolvedValue(png())
  })
  afterEach(() => {
    fetcher.mockReset()
    vi.unstubAllEnvs()
    vi.unstubAllGlobals()
  })

  it("lit un logo des médias, sans suivre de redirection", async () => {
    expect(await fetchLogo(LOGO)).toBe("data:image/png;base64,AQID")
    expect(fetcher.mock.calls[0]?.[1]).toMatchObject({ redirect: "error" })
  })

  const webp = async (width: number, height: number) =>
    new Uint8Array(
      await sharp({ create: { width, height, channels: 3, background: "#ff0000" } })
        .webp({ lossless: true, effort: 0 })
        .toBuffer(),
    )
  const served = (body: BodyInit) => new Response(body, { headers: { "Content-Type": "image/webp" } })

  it("rend un logo WebP en PNG, pas plus grand que l'icône", async () => {
    fetcher.mockResolvedValue(served(await webp(1280, 640)))
    const logo = await fetchLogo(LOGO.replace(".png", ".webp"))
    expect(logo).toMatch(/^data:image\/png;base64,/)
    const image = await sharp(Buffer.from(logo!.split(",")[1]!, "base64")).metadata()
    expect(image).toMatchObject({ format: "png", width: 512, height: 256 })
  })

  it.each([
    ["des octets qui ne sont pas du WebP", '<svg xmlns="http://www.w3.org/2000/svg" width="9" height="9"/>'],
    ["un WebP abîmé", "RIFF0000WEBPabîmé"],
  ])("refuse %s", async (_cas, body) => {
    fetcher.mockResolvedValue(served(body))
    expect(await fetchLogo(LOGO)).toBeNull()
  })

  it("refuse un WebP aux dimensions démesurées", async () => {
    fetcher.mockResolvedValue(served(await webp(4001, 4001)))
    expect(await fetchLogo(LOGO)).toBeNull()
  }, 30_000)

  it.each([
    "https://evil.test/logo.png",
    "https://media.butiki.test.evil.test/logo.png",
    "https://media.butiki.test@evil.test/logo.png",
    "http://gateway-bleu:8080/actuator",
    "pas une adresse",
  ])("n'appelle pas %s", async (url) => {
    expect(await fetchLogo(url)).toBeNull()
    expect(fetcher).not.toHaveBeenCalled()
  })

  it("n'appelle rien en production sans MEDIA_PUBLIC_URL", async () => {
    vi.stubEnv("MEDIA_PUBLIC_URL", undefined)
    vi.stubEnv("NODE_ENV", "production")
    expect(await fetchLogo("http://localhost:3902/shops/a/logo.png")).toBeNull()
    expect(fetcher).not.toHaveBeenCalled()
  })

  it("abandonne une redirection", async () => {
    fetcher.mockRejectedValue(new TypeError("unexpected redirect"))
    expect(await fetchLogo(LOGO)).toBeNull()
  })

  it("refuse une taille annoncée trop grande", async () => {
    fetcher.mockResolvedValue(png(new Uint8Array(1), { "Content-Length": "2000001" }))
    expect(await fetchLogo(LOGO)).toBeNull()
  })

  it("arrête la lecture au-delà de la borne", async () => {
    const cancel = vi.fn()
    const endless = new ReadableStream<Uint8Array>({
      pull: (controller) => controller.enqueue(new Uint8Array(500_000)),
      cancel,
    })
    fetcher.mockResolvedValue(png(endless))
    expect(await fetchLogo(LOGO)).toBeNull()
    expect(cancel).toHaveBeenCalled()
  })
})
