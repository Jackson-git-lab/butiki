/*
 * Service worker de la vitrine (un par boutique : chaque boutique a son propre nom d'hôte).
 * - Fichiers statiques (/_next/static, icônes) : cache d'abord, ils portent une empreinte dans leur nom.
 * - Pages de consultation déjà vues (accueil, produits, À propos, Contact) : stale-while-revalidate.
 * - Panier, commande, paiement, suivi, données du compte, API : jamais gardés, jamais servis depuis une copie.
 * - Hors connexion sans copie : page /hors-ligne.
 * Seules les requêtes GET de navigation et les fichiers statiques sont traités ; tout le reste passe tel quel.
 */
const VERSION = "v1"
const SHELL = `butiki-vitrine-shell-${VERSION}`
const STATIC = `butiki-vitrine-static-${VERSION}`
const PAGES = `butiki-vitrine-pages-${VERSION}`
const KNOWN = [SHELL, STATIC, PAGES]
const OFFLINE_URL = "/hors-ligne"
const MAX_PAGES = 60

// Les adresses de la boutique peuvent être préfixées par /boutique/<nom> quand on y accède sans sous-domaine.
const PREFIX = "(?:/boutique/[^/]+)?"
// Tout ce qui touche au panier, à la commande, au paiement et au suivi d'une commande (liens secrets).
const SENSITIVE = new RegExp(`^${PREFIX}/(?:panier|commande|paiement|suivi|s|api|auth|compte|mes-donnees)(?:/|$)`)
// Seules ces pages de consultation sont gardées.
const BROWSABLE = new RegExp(`^${PREFIX}/(?:|produits(?:/[0-9a-fA-F-]{36})?|a-propos|contact)/?$`)

const isCacheable = (response) =>
  response.ok &&
  !response.redirected &&
  !response.headers.has("Set-Cookie") &&
  !/no-store|private/i.test(response.headers.get("Cache-Control") || "")

self.addEventListener("install", (event) => {
  // La page hors ligne est mise de côté tout de suite ; si elle échoue, l'installation continue sans elle.
  event.waitUntil(
    caches
      .open(SHELL)
      .then((cache) => cache.add(OFFLINE_URL))
      .catch(() => {}),
  )
})

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((names) => Promise.all(names.filter((name) => !KNOWN.includes(name)).map((name) => caches.delete(name))))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener("message", (event) => {
  if (event.data?.type === "SKIP_WAITING") self.skipWaiting()
})

self.addEventListener("fetch", (event) => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== "GET" || url.origin !== self.location.origin) return
  // Requêtes de données de Next, ou portant une identité : jamais touchées.
  if (
    request.headers.has("RSC") ||
    request.headers.has("Next-Router-State-Tree") ||
    request.headers.has("Authorization")
  )
    return

  if (request.mode === "navigate") {
    if (SENSITIVE.test(url.pathname)) event.respondWith(networkOnly(request))
    else if (BROWSABLE.test(url.pathname) && !url.search) event.respondWith(staleWhileRevalidate(event))
    else event.respondWith(networkOnly(request))
    return
  }
  if (/^\/(?:_next\/static|icons)\//.test(url.pathname)) event.respondWith(cacheFirst(request))
})

async function offlinePage() {
  return (await caches.match(OFFLINE_URL)) || Response.error()
}

async function networkOnly(request) {
  try {
    return await fetch(request)
  } catch {
    return offlinePage()
  }
}

async function staleWhileRevalidate(event) {
  const request = event.request
  const cache = await caches.open(PAGES)
  const cached = await cache.match(request)
  const refresh = fetch(request).then(async (response) => {
    if (isCacheable(response) && /text\/html/.test(response.headers.get("Content-Type") || "")) {
      await cache.put(request, response.clone())
      await trim(cache)
    }
    return response
  })
  if (cached) {
    event.waitUntil(refresh.catch(() => {}))
    return cached
  }
  try {
    return await refresh
  } catch {
    return offlinePage()
  }
}

/** Garde les MAX_PAGES pages les plus récentes. */
async function trim(cache) {
  const keys = await cache.keys()
  await Promise.all(keys.slice(0, Math.max(0, keys.length - MAX_PAGES)).map((key) => cache.delete(key)))
}

async function cacheFirst(request) {
  const cache = await caches.open(STATIC)
  const hit = await cache.match(request)
  if (hit) return hit
  const response = await fetch(request)
  if (isCacheable(response)) await cache.put(request, response.clone())
  return response
}
