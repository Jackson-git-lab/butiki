"use server"

import { unsubscribeSms } from "../../../../../../lib/sms-subscription"

/** Retire l'accord aux offres par SMS ; faux si la demande n'a pas abouti. */
export async function stopSmsOffers(slug: string, token: string) {
  try {
    return (await unsubscribeSms(slug, token))?.subscribed === false
  } catch {
    return false
  }
}
