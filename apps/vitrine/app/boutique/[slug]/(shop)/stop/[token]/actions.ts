"use server"

import { redirect } from "next/navigation"
import { unsubscribeSms } from "../../../../../../lib/sms-subscription"

/** Retire l'accord aux offres par SMS puis recharge la page, qui montre le résultat ou l'échec. */
export async function stopSmsOffers(slug: string, token: string) {
  let done = false
  try {
    done = (await unsubscribeSms(slug, token))?.subscribed === false
  } catch {
    // La page le dit et laisse réessayer.
  }
  redirect(done ? `/stop/${token}` : `/stop/${token}?echec=1`)
}
