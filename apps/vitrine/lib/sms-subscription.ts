import type { CommerceComponents as components } from "@butiki/api-client"

export type SmsSubscription = components["schemas"]["SmsSubscription"]

/** Passerelle de l'API, appelée côté serveur uniquement. */
const API_URL = process.env.API_URL ?? "http://localhost:8080"

const SLUG = /^[a-z0-9-]{1,63}$/
const TOKEN = /^[A-Za-z0-9_-]{34}$/

/** `null` : lien malformé, falsifié ou d'une autre boutique. */
async function call(slug: string, token: string, stop: boolean): Promise<SmsSubscription | null> {
  if (!SLUG.test(slug) || !TOKEN.test(token)) return null
  const path = `/public/shops/${slug}/sms-subscription/${token}${stop ? "/stop" : ""}`
  const response = await fetch(`${API_URL}${path}`, {
    method: stop ? "POST" : "GET",
    headers: { Accept: "application/json" },
    cache: "no-store",
  })
  if (response.status === 404) return null
  if (!response.ok) throw new Error(`API ${response.status} sur un désabonnement`)
  return (await response.json()) as SmsSubscription
}

export const loadSmsSubscription = (slug: string, token: string) => call(slug, token, false)
export const unsubscribeSms = (slug: string, token: string) => call(slug, token, true)
