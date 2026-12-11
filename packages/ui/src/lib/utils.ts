import { clsx, type ClassValue } from "clsx"
import { twMerge } from "tailwind-merge"
import { COUNTRIES, getCountry, type Country } from "./countries"

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

const formats = new Map<string, Intl.NumberFormat>()

/** Séparateur de milliers anglais (30,000) dans les pays anglophones ; décimales seulement s'il y en a. */
function number(value: number, country: Country | undefined, digits: number) {
  const locale = country?.lang === "en" ? "en-GB" : "fr-FR"
  const key = `${locale}:${digits}`
  let format = formats.get(key)
  if (!format) {
    format = new Intl.NumberFormat(locale, { minimumFractionDigits: digits, maximumFractionDigits: digits })
    formats.set(key, format)
  }
  return format.format(value)
}

const byCurrency = (currency: string) => COUNTRIES.find((c) => c.currency === currency)

/** Montant en unités mineures (ce que renvoie l'API) ramené à l'unité de la devise : 1050 bututs → 10.5 GMD. */
export function majorAmount(amount: number, currency: string): number {
  return Math.round(amount) / 10 ** (byCurrency(currency)?.currencyExponent ?? 0)
}

/**
 * Montant en unités mineures → « 15 000 FCFA », « 1,500.50 GMD ». Ne dépend que de ses arguments (rendu serveur de
 * plusieurs boutiques). Espace insécable avant l'unité : le prix n'est jamais coupé.
 */
export function formatMoney(amount: number, currency: string): string {
  const country = byCurrency(currency)
  const value = majorAmount(amount, currency)
  const digits = Number.isInteger(value) ? 0 : (country?.currencyExponent ?? 0)
  return `${number(value, country, digits)}\u00a0${country?.currencyLabel ?? currency}`
}

/** Maquette uniquement : montant en unités entières, dans la devise du pays choisi (`setCountryCode`). */
export function formatFCFA(amount: number): string {
  const country = getCountry()
  return `${number(Math.round(amount), country, 0)}\u00a0${country.currencyLabel}`
}

/** « 15 000 » → 15000 ; null si vide. */
export function parseAmount(input: string): number | null {
  const digits = input.replace(/\D+/g, "")
  return digits ? Number(digits) : null
}
