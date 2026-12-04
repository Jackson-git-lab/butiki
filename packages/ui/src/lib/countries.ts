/**
 * Pays où Wave fonctionne, avec leur indicatif, le format des numéros et la devise.
 * Butiki est en français partout ; seuls l'indicatif, les numéros, la devise et les villes changent.
 */
export interface Country {
  code: string
  name: string
  dial: string
  /** Nombre de chiffres du numéro national (sans l'indicatif). */
  digits: number
  /** Regroupement des chiffres pour l'affichage : [2, 3, 2, 2] → « 77 123 45 67 ». */
  groups: number[]
  /** Début d'un numéro mobile d'exemple. */
  mobilePrefix: string
  currency: string
  /** Libellé affiché après le montant. */
  currencyLabel: string
  city: string
  /** Communes ou quartiers d'exemple, regroupés en zones de livraison. */
  areas: Array<{ name: string; areas: string[] }>
  /** Langue de la boutique côté client : anglais en Ouganda, en Gambie et en Sierra Leone. */
  lang?: "fr" | "en"
}

export const COUNTRIES: Country[] = [
  {
    code: "CI", name: "Côte d’Ivoire", dial: "225", digits: 10, groups: [2, 2, 2, 2, 2], mobilePrefix: "07", currency: "XOF", currencyLabel: "FCFA", city: "Abidjan",
    areas: [
      { name: "Abidjan centre", areas: ["Cocody", "Plateau", "Marcory", "Treichville", "Adjamé"] },
      { name: "Abidjan nord et ouest", areas: ["Yopougon", "Abobo", "Attécoubé", "Koumassi", "Port-Bouët"] },
      { name: "Bingerville", areas: ["Bingerville"] },
    ],
  },
  {
    code: "SN", name: "Sénégal", dial: "221", digits: 9, groups: [2, 3, 2, 2], mobilePrefix: "77", currency: "XOF", currencyLabel: "FCFA", city: "Dakar",
    areas: [
      { name: "Dakar centre", areas: ["Plateau", "Médina", "Fann", "Point E", "Mermoz"] },
      { name: "Dakar nord", areas: ["Parcelles Assainies", "Grand Yoff", "Ouakam", "Ngor", "Yoff"] },
      { name: "Banlieue", areas: ["Pikine", "Guédiawaye", "Keur Massar", "Rufisque"] },
    ],
  },
  {
    code: "ML", name: "Mali", dial: "223", digits: 8, groups: [2, 2, 2, 2], mobilePrefix: "70", currency: "XOF", currencyLabel: "FCFA", city: "Bamako",
    areas: [
      { name: "Rive gauche", areas: ["Commune I", "Commune II", "Commune III", "Commune IV"] },
      { name: "Rive droite", areas: ["Commune V", "Commune VI"] },
      { name: "Kati", areas: ["Kati"] },
    ],
  },
  {
    code: "BF", name: "Burkina Faso", dial: "226", digits: 8, groups: [2, 2, 2, 2], mobilePrefix: "70", currency: "XOF", currencyLabel: "FCFA", city: "Ouagadougou",
    areas: [
      { name: "Ouaga centre", areas: ["Arrondissement 1", "Arrondissement 2", "Arrondissement 3", "Arrondissement 4"] },
      { name: "Ouaga périphérie", areas: ["Arrondissement 5", "Arrondissement 6", "Arrondissement 7", "Arrondissement 8", "Arrondissement 9"] },
      { name: "Saaba", areas: ["Saaba"] },
    ],
  },
  {
    code: "NE", name: "Niger", dial: "227", digits: 8, groups: [2, 2, 2, 2], mobilePrefix: "90", currency: "XOF", currencyLabel: "FCFA", city: "Niamey",
    areas: [
      { name: "Niamey centre", areas: ["Commune I", "Commune II", "Commune III"] },
      { name: "Niamey périphérie", areas: ["Commune IV", "Commune V"] },
      { name: "Kollo", areas: ["Kollo"] },
    ],
  },
  {
    code: "CM", name: "Cameroun", dial: "237", digits: 9, groups: [1, 2, 2, 2, 2], mobilePrefix: "6", currency: "XAF", currencyLabel: "FCFA", city: "Douala",
    areas: [
      { name: "Douala centre", areas: ["Akwa", "Bonanjo", "Bonapriso", "Deïdo"] },
      { name: "Douala périphérie", areas: ["Makepe", "Logbessou", "Bonabéri", "Ndokoti"] },
      { name: "Yaoundé", areas: ["Yaoundé"] },
    ],
  },
  {
    code: "GN", name: "Guinée", dial: "224", digits: 9, groups: [3, 2, 2, 2], mobilePrefix: "62", currency: "GNF", currencyLabel: "GNF", city: "Conakry",
    areas: [
      { name: "Conakry centre", areas: ["Kaloum", "Dixinn", "Matam"] },
      { name: "Conakry périphérie", areas: ["Ratoma", "Matoto"] },
      { name: "Coyah", areas: ["Coyah", "Dubréka"] },
    ],
  },
  {
    code: "GM", lang: "en", name: "Gambie", dial: "220", digits: 7, groups: [3, 4], mobilePrefix: "30", currency: "GMD", currencyLabel: "GMD", city: "Banjul",
    areas: [
      { name: "Grand Banjul", areas: ["Banjul", "Bakau", "Serrekunda"] },
      { name: "West Coast", areas: ["Brikama", "Brusubi"] },
    ],
  },
  {
    code: "SL", lang: "en", name: "Sierra Leone", dial: "232", digits: 8, groups: [2, 3, 3], mobilePrefix: "76", currency: "SLE", currencyLabel: "SLE", city: "Freetown",
    areas: [
      { name: "Freetown centre", areas: ["Central", "East End"] },
      { name: "Freetown ouest", areas: ["West End", "Lumley", "Aberdeen"] },
    ],
  },
  {
    code: "UG", lang: "en", name: "Ouganda", dial: "256", digits: 9, groups: [3, 3, 3], mobilePrefix: "77", currency: "UGX", currencyLabel: "UGX", city: "Kampala",
    areas: [
      { name: "Kampala centre", areas: ["Central", "Nakawa", "Kawempe"] },
      { name: "Kampala sud et ouest", areas: ["Makindye", "Rubaga"] },
      { name: "Entebbe", areas: ["Entebbe"] },
    ],
  },
]

let current: Country = COUNTRIES[0]!

/** Pays de la boutique en cours. */
export const getCountry = () => current
export function setCountryCode(code: string) {
  current = COUNTRIES.find((c) => c.code === code) ?? current
}

/** Garde les chiffres, à la longueur du numéro national. */
export const phoneDigits = (input: string, c: Country = current) => input.replace(/\D+/g, "").slice(0, c.digits)

/** « 771234567 » → « 77 123 45 67 » selon le format du pays. */
export function formatPhone(input: string, c: Country = current): string {
  const d = phoneDigits(input, c)
  const out: string[] = []
  let i = 0
  for (const g of c.groups) {
    if (i >= d.length) break
    out.push(d.slice(i, i + g))
    i += g
  }
  if (i < d.length) out.push(d.slice(i))
  return out.join(" ")
}

/** « +221 77 123 45 67 » avec espaces insécables, pour l'affichage. */
export const intlPhone = (input: string, c: Country = current) => `+${c.dial} ${formatPhone(input, c).replace(/ /g, " ")}`

/** Message d'erreur si le numéro n'a pas la bonne longueur, sinon null. */
export const phoneError = (input: string, c: Country = current) =>
  phoneDigits(input, c).length === c.digits ? null : `Le numéro doit avoir ${c.digits} chiffres, par exemple ${formatPhone(examplePhone(c), c)}.`

/** Numéro d'exemple au bon format. */
export const examplePhone = (c: Country = current) => (c.mobilePrefix + "12345678901234").slice(0, c.digits)

/** Lien d'appel et lien WhatsApp. */
export const telHref = (input: string, c: Country = current) => `tel:+${c.dial}${phoneDigits(input, c)}`
export const waHref = (input: string, c: Country = current) => `https://wa.me/${c.dial}${phoneDigits(input, c)}`
