/*
 * Service worker du back-office.
 * - Fichiers de l'application (app shell) : gardés pour s'ouvrir sans réseau.
 * - Lecture : dernières réponses de l'API déjà consultées (commandes, produits, boutique), servies seulement
 *   quand le réseau échoue.
 * - Écriture : jamais interceptée ni mise en file d'attente (pas de doublon de commande ou de paiement).
 * Les caches de données sont vidés à la connexion, à la déconnexion et sur toute réponse 401/403.
 */
const VERSION = "v1"
const SHELL = `butiki-bo-shell-${VERSION}`
const ASSETS = `butiki-bo-assets-${VERSION}`
const DATA = `butiki-bo-data-${VERSION}`
const KNOWN = [SHELL, ASSETS, DATA]

// Lectures de l'API gardées pour le mode hors ligne : jamais d'authentification, de paiement ni de factures.
const READABLE = /\/(?:me|shops\/[^/]+(?:\/(?:orders|products|categories|dashboard)(?:\/[^/]+)?)?)$/
// Appels qui ouvrent ou ferment une session : les données gardées appartiennent à la session précédente.
const SESSION_CHANGE = /\/auth\/(?:otp\/verify|email\/verify|2fa\/verify|logout|google|shop)$/

const isCacheable = (response) =>
  response.ok && !response.redirected && !/no-store/i.test(response.headers.get("Cache-Control") || "")

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(SHELL)
      .then((cache) => cache.addAll(["/offline.html", "/manifest.webmanifest", "/icons/icon-192.png"]))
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
  if (event.data?.type === "CLEAR_DATA") event.waitUntil(caches.delete(DATA))
})

self.addEventListener("fetch", (event) => {
  const request = event.request
  const url = new URL(request.url)

  if (request.method !== "GET") {
    // Écritures : on ne touche à rien ; seule une ouverture ou fermeture de session vide les données gardées.
    if (SESSION_CHANGE.test(url.pathname)) event.waitUntil(caches.delete(DATA))
    return
  }

  if (request.mode === "navigate") {
    if (url.origin === self.location.origin) event.respondWith(navigate(event))
    return
  }
  if (url.origin === self.location.origin && /^\/(?:assets|icons)\//.test(url.pathname)) {
    event.respondWith(cacheFirst(request, ASSETS))
    return
  }
  if (READABLE.test(url.pathname) && !url.pathname.includes("/auth/")) {
    event.respondWith(networkFirstData(request))
  }
})

async function navigate(event) {
  try {
    const response = await fetch(event.request)
    if (isCacheable(response) && /text\/html/.test(response.headers.get("Content-Type") || "")) {
      event.waitUntil(keepShell(response.clone()).catch(() => {}))
    }
    return response
  } catch {
    // Toutes les routes de la SPA servent la même page : la copie de l'app shell ouvre n'importe quel écran.
    return (
      (await caches.match("/", { ignoreSearch: true })) || (await caches.match("/offline.html")) || Response.error()
    )
  }
}

/** Garde la page d'accueil de la SPA et les fichiers (JS, CSS) qu'elle référence. */
async function keepShell(response) {
  const html = await response.text()
  const shell = await caches.open(SHELL)
  await shell.put("/", new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8" } }))
  const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((match) => match[1])
  const cache = await caches.open(ASSETS)
  await Promise.all(assets.map((asset) => cache.match(asset).then((hit) => hit || cache.add(asset))))
}

async function cacheFirst(request, name) {
  const cache = await caches.open(name)
  const hit = await cache.match(request)
  if (hit) return hit
  const response = await fetch(request)
  if (isCacheable(response)) await cache.put(request, response.clone())
  return response
}

async function networkFirstData(request) {
  const cache = await caches.open(DATA)
  try {
    const response = await fetch(request)
    if (response.status === 401 || response.status === 403) {
      await caches.delete(DATA)
    } else if (isCacheable(response)) {
      await cache.put(request.url, response.clone())
    }
    return response
  } catch (error) {
    const hit = await cache.match(request.url)
    if (hit) return hit
    throw error
  }
}
