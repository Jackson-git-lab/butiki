// Test de charge de la vitrine et de l'API publique (voir docs/charge.md).
//
//   k6 run -e SCENARIO=mix -e TARGET_RPS=150 -e DATA_FILE=.donnees/boutique.json tests/charge/charge.js
//
// Chaque itération fait 3 requêtes, quel que soit le scénario : le débit visé (requêtes par seconde)
// se convertit donc simplement en itérations par seconde.
import http from "k6/http"
import { check } from "k6"

const env = (name, fallback) => (__ENV[name] !== undefined && __ENV[name] !== "" ? __ENV[name] : fallback)
const num = (name, fallback) => Number(env(name, fallback))

const API_URL = env("API_URL", "http://localhost:8080").replace(/\/$/, "")
const VITRINE_URL = env("VITRINE_URL", "http://localhost:3000").replace(/\/$/, "")
const SCENARIO = env("SCENARIO", "mix")
const TARGET_RPS = num("TARGET_RPS", 150)
const DURATION = env("DURATION", "2m")
const RAMP_UP = env("RAMP_UP", "30s")
const REQUESTS_PER_ITERATION = 3

// Seuils : variables d'environnement, valeurs par défaut de l'objectif sur un seul serveur.
const P95_READ_MS = num("P95_READ_MS", 500)
const P95_WRITE_MS = num("P95_WRITE_MS", 1000)
const MAX_ERROR_RATE = num("MAX_ERROR_RATE", 0.01)

// Boutique créée par le seed de la recette (tests/e2e/charge).
const shop = JSON.parse(open(env("DATA_FILE", "./.donnees/boutique.json")))

// Part de chaque parcours dans le mix (en %) ; le reste va à la lecture.
const SHARE_CART = num("SHARE_CART", 15)
const SHARE_ORDER = num("SHARE_ORDER", 5)

const FLOWS = { navigation: navigation, panier: panier, commande: commande }

function scenarioFor(exec, rate) {
  return {
    executor: "ramping-arrival-rate",
    exec,
    startRate: 1,
    timeUnit: "1s",
    preAllocatedVUs: num("PRE_ALLOCATED_VUS", 100),
    maxVUs: num("MAX_VUS", 1000),
    stages: [
      { duration: RAMP_UP, target: rate },
      { duration: DURATION, target: rate },
    ],
  }
}

const iterationsPerSecond = Math.max(1, Math.round(TARGET_RPS / REQUESTS_PER_ITERATION))

function scenarios() {
  if (SCENARIO === "mix") return { mix: scenarioFor("mix", iterationsPerSecond) }
  if (!FLOWS[SCENARIO]) throw new Error(`SCENARIO inconnu : ${SCENARIO} (navigation, panier, commande ou mix)`)
  return { [SCENARIO]: scenarioFor(SCENARIO, iterationsPerSecond) }
}

// Un seuil sur une étiquette sans aucune requête ne dirait rien : on ne pose que ceux du scénario lancé.
function thresholds() {
  const uses = (type) =>
    SCENARIO === "mix" || SCENARIO === { lecture: "navigation", panier: "panier", commande: "commande" }[type]
  const result = { http_req_failed: [`rate<${MAX_ERROR_RATE}`], checks: [`rate>${1 - MAX_ERROR_RATE}`] }
  if (uses("lecture")) result["http_req_duration{type:lecture}"] = [`p(95)<${P95_READ_MS}`]
  if (uses("panier")) result["http_req_duration{type:panier}"] = [`p(95)<${P95_WRITE_MS}`]
  if (uses("commande")) result["http_req_duration{type:commande}"] = [`p(95)<${P95_WRITE_MS}`]
  return result
}

export const options = {
  scenarios: scenarios(),
  thresholds: thresholds(),
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "max"],
}

const pick = (list) => list[Math.floor(Math.random() * list.length)]

function uuid() {
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = Math.floor(Math.random() * 16)
    return (c === "x" ? r : (r & 0x3) | 0x8).toString(16)
  })
}

function phone() {
  // Numéro ivoirien fictif ; les numéros finissant par 0409 sont réservés par le faux Jèko.
  const digits = String(Math.floor(Math.random() * 1e8)).padStart(8, "0")
  return `+22507${digits.endsWith("0409") ? "00000001" : digits}`
}

// Pages de la vitrine : le sous-domaine de la boutique passe par l'en-tête Host.
function page(path, type) {
  const name = `vitrine ${path.replace(/[0-9a-f-]{36}/, ":id")}`
  const response = http.get(`${VITRINE_URL}${path}`, {
    headers: { Host: `${shop.slug}.${new URL(VITRINE_URL).host}` },
    tags: { type, name },
  })
  check(response, { [`${name} : 200`]: (r) => r.status === 200 })
  return response
}

function api(method, path, body, type, extra = {}) {
  const name = `${method} ${path.replace(/[0-9a-f]{8}-[0-9a-f-]{27}/g, ":id").replace(shop.slug, ":slug")}`
  return http.request(method, `${API_URL}${path}`, body === undefined ? null : JSON.stringify(body), {
    headers: { "Content-Type": "application/json", ...extra },
    tags: { type, name },
  })
}

function line(product) {
  return { productId: product.id, variantId: null, quantity: 1, seenPriceAmount: product.priceAmount }
}

/** Lecture : accueil, liste des produits, fiche d'un produit. */
export function navigation() {
  const product = pick(shop.products)
  page("/", "lecture")
  page("/produits", "lecture")
  page(`/produits/${product.id}`, "lecture")
}

/** Panier : enregistrement, relecture, validation (frais et moyens de paiement). */
export function panier() {
  const base = `/public/shops/${shop.slug}/carts/${uuid()}`
  const body = { lines: [line(pick(shop.products))] }
  check(api("PUT", `${base}?pickup=true`, body, "panier"), { "panier enregistré": (r) => r.status === 200 })
  check(api("GET", `${base}?pickup=true`, undefined, "panier"), { "panier relu": (r) => r.status === 200 })
  check(api("POST", `${base}/validate?pickup=true`, {}, "panier"), { "panier validé": (r) => r.status === 200 })
}

/** Commande par l'API publique : panier, validation, création (stock réservé, paiement Wave chez le faux Jèko). */
export function commande() {
  const product = pick(shop.products)
  const base = `/public/shops/${shop.slug}/carts/${uuid()}`
  const lines = [line(product)]
  check(api("PUT", `${base}?pickup=true`, { lines }, "commande"), { "panier enregistré": (r) => r.status === 200 })
  const validated = api("POST", `${base}/validate?pickup=true`, {}, "commande")
  const ok = check(validated, { "panier validé": (r) => r.status === 200 })
  if (!ok) return
  const wave = (validated.json("paymentOptions") || []).find((option) => option.method === "WAVE")
  if (!check(wave, { "Wave proposé": (option) => option !== undefined })) return

  const order = api(
    "POST",
    "/orders",
    {
      shopSlug: shop.slug,
      cartId: base.split("/").pop(),
      lines,
      customer: { name: "Client de charge", phone: phone() },
      delivery: { method: "PICKUP" },
      paymentMethod: "WAVE",
      expectedPayableAmount: wave.payableAmount,
      smsMarketingConsent: false,
    },
    "commande",
    { "Idempotency-Key": uuid() },
  )
  check(order, { "commande créée": (r) => r.status === 200 || r.status === 201 })
}

/** Mix réaliste : lecture du catalogue en majorité, un peu de paniers, quelques commandes. */
export function mix() {
  const roll = Math.random() * 100
  if (roll < SHARE_ORDER) return commande()
  if (roll < SHARE_ORDER + SHARE_CART) return panier()
  return navigation()
}

const ms = (value) => (value === undefined ? "n/a" : `${value.toFixed(0)} ms`)

/** Résumé court, lisible en terminal et dans le résumé d'un job GitHub ; JSON complet à côté. */
export function handleSummary(data) {
  const m = data.metrics
  const duration = (name) => m[name] && m[name].values
  const rows = [["Ensemble", duration("http_req_duration")]]
  for (const type of ["lecture", "panier", "commande"]) {
    rows.push([type, duration(`http_req_duration{type:${type}}`)])
  }
  const failed = m.http_req_failed ? m.http_req_failed.values.rate : 0
  const lines = [
    `# Test de charge : ${SCENARIO}, ${TARGET_RPS} requêtes/s visées`,
    "",
    `- Requêtes : ${m.http_reqs.values.count} (débit moyen ${m.http_reqs.values.rate.toFixed(1)}/s)`,
    `- Erreurs HTTP : ${(failed * 100).toFixed(2)} % (seuil ${MAX_ERROR_RATE * 100} %)`,
    `- Itérations abandonnées faute de VU : ${m.dropped_iterations ? m.dropped_iterations.values.count : 0}`,
    "",
    "| Type | moyenne | médiane | p90 | p95 | max |",
    "| --- | --- | --- | --- | --- | --- |",
    ...rows
      .filter(([, v]) => v)
      .map(
        ([name, v]) =>
          `| ${name} | ${ms(v.avg)} | ${ms(v.med)} | ${ms(v["p(90)"])} | ${ms(v["p(95)"])} | ${ms(v.max)} |`,
      ),
    "",
  ]
  const out = lines.join("\n")
  const dir = env("RESULTS_DIR", "")
  const files = {}
  if (dir) {
    files[`${dir}/resume.md`] = out
    files[`${dir}/resume.json`] = JSON.stringify(data, null, 2)
  }
  return { stdout: out, ...files }
}
