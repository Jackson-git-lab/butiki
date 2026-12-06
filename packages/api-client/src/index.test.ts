import { expect, it, vi } from "vitest"
import { createApiClient } from "./index"

// Les contrats ne décrivent encore aucune route : on appelle le client sans le typage des chemins.
type UntypedGet = (path: string) => Promise<unknown>

it("envoie les requêtes à la passerelle avec les cookies de session", async () => {
  const fetch = vi.fn(async (_request: Request) => Response.json({ ok: true }))
  const api = createApiClient("https://api.butiki.test", { fetch })

  await (api.commerce.GET as unknown as UntypedGet)("/shops")

  const request = fetch.mock.calls[0]![0]
  expect(request.url).toBe("https://api.butiki.test/shops")
  expect(request.credentials).toBe("include")
})
