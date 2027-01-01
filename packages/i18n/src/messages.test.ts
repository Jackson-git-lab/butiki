import { describe, expect, it } from "vitest"
import { messages, resolveLocale } from "./index"
import { siteMessages } from "./site"

type Tree = { [key: string]: string | Tree }
// Textes des applications et du site public : les mêmes règles.
const all = { fr: { ...messages.fr, site: siteMessages.fr }, en: { ...messages.en, site: siteMessages.en } }

/** Toutes les entrées « clé.sous.clé » → texte d'un dictionnaire. */
function flatten(tree: Tree, prefix = ""): Record<string, string> {
  return Object.entries(tree).reduce<Record<string, string>>((acc, [key, value]) => {
    const path = prefix ? `${prefix}.${key}` : key
    return typeof value === "string" ? { ...acc, [path]: value } : { ...acc, ...flatten(value, path) }
  }, {})
}

const fr = flatten(all.fr as unknown as Tree)
const en = flatten(all.en as unknown as Tree)
const variables = (text: string) => [...text.matchAll(/\{(\w+)(?=[,}])/g)].map((m) => m[1]).sort()

describe("dictionnaires", () => {
  it("ont les mêmes clés en français et en anglais", () => {
    expect(Object.keys(en).sort()).toEqual(Object.keys(fr).sort())
  })

  it("utilisent les mêmes variables dans les deux langues", () => {
    for (const key of Object.keys(fr)) expect(variables(en[key] ?? ""), key).toEqual(variables(fr[key]!))
  })

  it("écrivent les variables au format ICU, avec de simples accolades", () => {
    for (const [key, text] of Object.entries({ ...fr, ...en })) expect(text, key).not.toMatch(/\{\{/)
  })

  it("n'ont pas de texte vide", () => {
    for (const [key, text] of Object.entries({ ...fr, ...en })) expect(text.trim(), key).not.toBe("")
  })
})

describe("typographie française", () => {
  it("met une espace insécable avant : ; ? ! % et à l'intérieur des guillemets", () => {
    for (const [key, text] of Object.entries(fr)) {
      expect(text, key).not.toMatch(/ [:;?!%»]/)
      expect(text, key).not.toMatch(/« /)
      expect(text, key).not.toMatch(/[^\s\u00a0\u202f][:;?!%](\s|$)/)
    }
  })

  it("emploie les guillemets français et l'apostrophe typographique", () => {
    for (const [key, text] of Object.entries(fr)) expect(text, key).not.toMatch(/["']/)
  })
})

describe("langue par défaut", () => {
  it("suit le pays de la boutique", () => {
    expect(resolveLocale({ country: "CI" })).toBe("fr")
    expect(resolveLocale({ country: "UG" })).toBe("en")
    expect(resolveLocale({ country: "GM" })).toBe("en")
  })

  it("respecte le choix de la personne", () => {
    expect(resolveLocale({ country: "UG", chosen: "fr" })).toBe("fr")
  })

  it("revient au français si le pays est inconnu ou le choix invalide", () => {
    expect(resolveLocale({})).toBe("fr")
    expect(resolveLocale({ country: "XX", chosen: "de" })).toBe("fr")
  })
})
