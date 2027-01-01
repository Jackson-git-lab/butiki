import type { Messages } from "@butiki/i18n"

/**
 * Textes des composants client, traduits côté serveur et passés tels quels : la bibliothèque de traduction
 * (et son analyseur ICU) ne part pas dans le JS du navigateur. Variables simples : {nom} ; pluriel : # et
 * deux variantes (…One / …Other).
 */
export type Labels = {
  cart: Messages["vitrine"]["cart"]
  product: Messages["vitrine"]["product"]
}

export type CheckoutLabels = Messages["vitrine"]["checkout"]
export type BuyerLabels = Messages["vitrine"]["buyer"]

export function fill(template: string, values: Record<string, string | number>) {
  return template.replace(/\{(\w+)\}/g, (match, key: string) => (key in values ? String(values[key]) : match))
}

const rules = new Map<string, Intl.PluralRules>()

export function plural(locale: string, count: number, one: string, other: string) {
  let rule = rules.get(locale)
  if (!rule) rules.set(locale, (rule = new Intl.PluralRules(locale)))
  return (rule.select(count) === "one" ? one : other).replace(/#/g, String(count))
}
