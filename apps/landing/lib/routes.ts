import { locales, type Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"

export type ArticleSlug = keyof (typeof siteMessages)["fr"]["help"]["articles"]
export const ARTICLE_SLUGS = Object.keys(siteMessages.fr.help.articles) as ArticleSlug[]

/** Pages du site, sans la langue. Le back-office pointe sur « cgu » et « confidentialite ». */
export const PAGES = [
  "",
  "tarifs",
  "exemples",
  "aide",
  ...ARTICLE_SLUGS.map((slug) => `aide/${slug}` as const),
  "cgu",
  "confidentialite",
  "mentions",
] as const
export type Page = (typeof PAGES)[number]

/** Adresse d'une page : français à la racine, anglais sous /en. Une ancre suit la page (« tarifs », « #modeles »). */
export function href(locale: Locale, target: string = "") {
  const [path = "", anchor] = target.replace(/^\//, "").split("#")
  const parts = [locale === "fr" ? "" : locale, path].filter(Boolean)
  return `${parts.length ? `/${parts.join("/")}/` : "/"}${anchor ? `#${anchor}` : ""}`
}

/** Segments de l'URL → langue et page ; null pour une adresse inconnue. */
export function resolveRoute(segments: string[] = []): { locale: Locale; page: Page } | null {
  const locale: Locale = segments[0] === "en" ? "en" : "fr"
  const page = (locale === "en" ? segments.slice(1) : segments).join("/")
  return PAGES.includes(page as Page) ? { locale, page: page as Page } : null
}

export const allRoutes = () =>
  locales.flatMap((locale) => PAGES.map((page) => ({ path: href(locale, page).split("/").filter(Boolean) })))
