import { env } from "./env"

interface SimPayment {
  id: string
  status: string
  amountCents: number
  reference?: string
}

interface SimWebhook {
  event: string
  body: string
  statuses: number[]
}

interface SimState {
  paymentRequests: SimPayment[]
  webhooks: SimWebhook[]
}

/** État complet du faux Jèko : demandes de paiement, webhooks envoyés. */
export async function simState(): Promise<SimState> {
  const response = await fetch(`${env.jeko}/sim/state`)
  if (!response.ok) throw new Error(`Faux Jèko : HTTP ${response.status}`)
  return (await response.json()) as SimState
}

/** Panne ou comportement à provoquer chez le faux Jèko, une fois (ex. `WEBHOOK_DUPLICATE`). */
export async function injectFault(type: string) {
  const response = await fetch(`${env.jeko}/sim/faults`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ type }),
  })
  if (!response.ok) throw new Error(`Faux Jèko, panne ${type} : HTTP ${response.status}`)
}

/** Identifiant de la demande de paiement d'une page de paiement du faux Jèko (`…/sim/pay/{id}`). */
export function paymentIdOf(url: string): string {
  const id = new URL(url).pathname.split("/").pop()
  if (!id) throw new Error(`Adresse de paiement inattendue : ${url}`)
  return id
}

/** Webhooks de paiement envoyés pour une demande donnée. */
export async function webhooksFor(paymentId: string): Promise<SimWebhook[]> {
  return (await simState()).webhooks.filter((webhook) => webhook.body.includes(paymentId))
}
