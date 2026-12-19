/**
 * Outils de test des service workers écrits à la main (public/sw.js des applications) : le script est exécuté avec
 * un faux `self`, un faux CacheStorage en mémoire et un `fetch` simulé, puis on lui envoie de vrais événements.
 */

type Handler = (event: unknown) => void

export interface FakeCache {
  match(key: Request | string, options?: { ignoreSearch?: boolean }): Promise<Response | undefined>
  put(key: Request | string, response: Response): Promise<void>
  add(key: Request | string): Promise<void>
  addAll(keys: (Request | string)[]): Promise<void>
  keys(): Promise<Request[]>
  delete(key: Request | string): Promise<boolean>
}

export interface FakeCaches {
  stores: Map<string, Map<string, Response>>
  open(name: string): Promise<FakeCache>
  match(key: Request | string, options?: { ignoreSearch?: boolean }): Promise<Response | undefined>
  keys(): Promise<string[]>
  delete(name: string): Promise<boolean>
}

export type FetchMock = (request: Request) => Promise<Response>

export function createCaches(origin: string, fetchImpl: () => FetchMock): FakeCaches {
  const stores = new Map<string, Map<string, Response>>()
  const urlOf = (key: Request | string) => new URL(typeof key === "string" ? key : key.url, origin).href
  const lookup = (store: Map<string, Response>, key: Request | string, ignoreSearch = false) => {
    const url = urlOf(key)
    const strip = (u: string) => u.replace(/\?.*$/, "")
    for (const [stored, response] of store) {
      if (stored === url || (ignoreSearch && strip(stored) === strip(url))) return response.clone()
    }
    return undefined
  }
  const cacheFor = (store: Map<string, Response>): FakeCache => ({
    match: async (key, options) => lookup(store, key, options?.ignoreSearch),
    put: async (key, response) => void store.set(urlOf(key), response),
    add: async (key) => {
      const response = await fetchImpl()(typeof key === "string" ? new Request(urlOf(key)) : key)
      if (!response.ok) throw new TypeError("réponse en échec")
      store.set(urlOf(key), response)
    },
    addAll: async (keys) => {
      for (const key of keys) await cacheFor(store).add(key)
    },
    keys: async () => [...store.keys()].map((url) => new Request(url)),
    delete: async (key) => store.delete(urlOf(key)),
  })
  return {
    stores,
    open: async (name) => {
      if (!stores.has(name)) stores.set(name, new Map())
      return cacheFor(stores.get(name)!)
    },
    match: async (key, options) => {
      for (const store of stores.values()) {
        const hit = lookup(store, key, options?.ignoreSearch)
        if (hit) return hit
      }
      return undefined
    },
    keys: async () => [...stores.keys()],
    delete: async (name) => stores.delete(name),
  }
}

export interface LoadedWorker {
  caches: FakeCaches
  fetch: { mock: FetchMock }
  /** Envoie un événement fetch ; renvoie la réponse choisie par le worker, ou `null` s'il laisse passer la requête. */
  dispatchFetch(request: Request): Promise<Response | null>
  dispatch(type: string, data?: unknown): Promise<void>
  calls: { skipWaiting: number }
}

/** Exécute `source` (le contenu d'un sw.js) et renvoie de quoi lui parler. */
export function loadWorker(source: string, options: { origin: string; fetch: FetchMock }): LoadedWorker {
  const handlers = new Map<string, Handler>()
  const calls = { skipWaiting: 0 }
  const ref = { mock: options.fetch }
  const cacheStorage = createCaches(options.origin, () => ref.mock)
  const self = {
    location: new URL(options.origin),
    addEventListener: (type: string, handler: Handler) => void handlers.set(type, handler),
    skipWaiting: () => void (calls.skipWaiting += 1),
    clients: { claim: async () => {} },
  }
  new Function("self", "caches", "fetch", "Response", "Request", "URL", source)(
    self,
    cacheStorage,
    (request: Request) => ref.mock(request),
    Response,
    Request,
    URL,
  )

  const run = async (type: string, event: Record<string, unknown>) => {
    const pending: Promise<unknown>[] = []
    let answer: Promise<Response> | null = null
    const handler = handlers.get(type)
    handler?.({
      ...event,
      waitUntil: (p: Promise<unknown>) => void pending.push(p),
      respondWith: (p: Promise<Response>) => void (answer = p),
    })
    const response = answer ? await (answer as Promise<Response>) : null
    await Promise.all(pending)
    return response
  }

  return {
    caches: cacheStorage,
    fetch: ref,
    calls,
    dispatchFetch: (request) => run("fetch", { request }),
    dispatch: async (type, data) => void (await run(type, { data })),
  }
}
