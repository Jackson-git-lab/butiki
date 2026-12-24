/*
 * Textes réellement envoyés : ceux du service Notifications, lus tels quels à la construction de l'application, pour
 * que l'écran ne puisse pas montrer autre chose que ce qui part.
 */
import en from "../../../../services/notifications/src/main/resources/notifications/messages_en.properties?raw"
import fr from "../../../../services/notifications/src/main/resources/notifications/messages_fr.properties?raw"
import type { Locale } from "@butiki/i18n"

const parse = (file: string) =>
  new Map(
    file.split("\n").flatMap((line) => {
      const found = /^([\w.-]+)=(.*)$/.exec(line.trimEnd())
      return found ? [[found[1]!, found[2]!] as const] : []
    }),
  )

const CATALOG = { fr: parse(fr), en: parse(en) }

export const CUSTOMER_TEMPLATES = [
  "order-received",
  "order-shipped",
  "order-ready",
  "order-cancelled",
  "order-refunded",
] as const
export const MERCHANT_TEMPLATES = ["merchant-new-order-cod", "merchant-payout-blocked"] as const
export type Template = (typeof CUSTOMER_TEMPLATES)[number] | (typeof MERCHANT_TEMPLATES)[number]

/** Le SMS d'un gabarit, ses variables {{nom}} remplacées par les exemples. */
export function preview(template: Template, locale: Locale, variables: Record<string, string>) {
  const text = CATALOG[locale].get(`${template}.sms`)
  if (text === undefined) throw new Error(`Gabarit inconnu : ${template}`)
  return text.replace(/\{\{(\w+)\}\}/g, (placeholder, name: string) => variables[name] ?? placeholder)
}

/** Nombre de SMS facturés : 160 caractères pour un seul, 153 par partie au-delà. */
export const smsParts = (text: string) => (text.length <= 160 ? 1 : Math.ceil(text.length / 153))
