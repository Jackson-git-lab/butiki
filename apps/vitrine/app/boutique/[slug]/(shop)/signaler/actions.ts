"use server"

import { redirect } from "next/navigation"
import { visitorFetch } from "../../../../../lib/visitor"

const SLUG = /^[a-z0-9-]{1,63}$/
const UUID = /^[0-9a-f-]{36}$/i

/**
 * Envoie le signalement à Commerce, puis renvoie vers la page avec le résultat. Le formulaire fonctionne sans script :
 * tout passe par les champs et l'adresse de retour.
 */
export async function sendReport(form: FormData): Promise<void> {
  const slug = String(form.get("slug") ?? "")
  const product = String(form.get("product") ?? "")
  const productId = UUID.test(product) ? product : undefined
  const reason = String(form.get("reason") ?? "")
  const comment = String(form.get("comment") ?? "")
    .trim()
    .slice(0, 300)
  let sent = false
  if (SLUG.test(slug)) {
    try {
      const response = await visitorFetch(
        `/public/shops/${slug}/reports`,
        { method: "POST", body: JSON.stringify({ productId, reason, comment: comment || undefined }) },
        { "Content-Type": "application/json" },
      )
      sent = response.ok
    } catch {
      // Passerelle injoignable : le client réessaiera.
    }
  }
  const query = new URLSearchParams(sent ? { envoye: "1" } : { erreur: "1" })
  if (!sent && productId) query.set("produit", productId)
  redirect(`/signaler?${query}`)
}
