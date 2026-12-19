/** Adresses de la pile de développement ; chacune se surcharge par une variable d'environnement. */
const url = (name: string, fallback: string) => (process.env[name] ?? fallback).replace(/\/$/, "")

export const env = {
  /** Passerelle : seul point d'entrée de l'API. */
  api: url("E2E_API_URL", "http://localhost:8080"),
  /** Hôte de la vitrine ; chaque boutique y a son sous-domaine (`ma-boutique.localhost`). */
  vitrine: url("E2E_VITRINE_URL", "http://localhost:3000"),
  /** Faux Jèko (tools/jeko-sim). */
  jeko: url("E2E_JEKO_URL", "http://localhost:8090"),
  /** Boîte de réception de développement (Mailpit). */
  mailpit: url("E2E_MAILPIT_URL", "http://localhost:8025"),
  /** Service Paiements, appelé en direct pour rejouer un webhook. */
  payments: url("E2E_PAYMENTS_URL", "http://localhost:8083"),
}

/** Adresse d'une boutique sur la vitrine : le sous-domaine porte le nom de la boutique. */
export function shopUrl(slug: string, path = "/"): string {
  const base = new URL(env.vitrine)
  return `${base.protocol}//${slug}.${base.host}${path}`
}
