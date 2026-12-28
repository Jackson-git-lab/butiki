import { afterEach, beforeEach, expect, it, vi } from "vitest"

const revalidateTag = vi.fn()
vi.mock("next/cache", () => ({ revalidateTag: (...args: unknown[]) => revalidateTag(...args) }))

const { POST } = await import("./route")

const call = (body: unknown, token = "secret") =>
  POST(
    new Request("http://vitrine/api/revalidate", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Revalidate-Token": token },
      body: JSON.stringify(body),
    }),
  )

beforeEach(() => vi.stubEnv("VITRINE_REVALIDATE_TOKEN", "secret"))
afterEach(() => {
  vi.unstubAllEnvs()
  revalidateTag.mockReset()
})

it("régénère les pages de la boutique signalée", async () => {
  const response = await call({ slug: "chez-awa" })

  expect(response.status).toBe(204)
  expect(revalidateTag).toHaveBeenCalledWith("shop:chez-awa", { expire: 0 })
})

it("refuse un appel sans le bon secret ou avec une adresse invalide", async () => {
  expect((await call({ slug: "chez-awa" }, "faux")).status).toBe(401)
  expect((await call({ slug: "chez-awa" }, "")).status).toBe(401)
  expect((await call({ slug: "../tout" })).status).toBe(400)
  expect(revalidateTag).not.toHaveBeenCalled()
})

it("refuse tout appel quand le secret n'est pas réglé", async () => {
  vi.stubEnv("VITRINE_REVALIDATE_TOKEN", "")

  expect((await call({ slug: "chez-awa" }, "")).status).toBe(401)
  expect(revalidateTag).not.toHaveBeenCalled()
})
