import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import type { Metadata } from "next"
import cover from "../../../packages/ui/playground/public/exemples/fond-accueil.webp"
import { SITE_URL } from "./config"
import { href, type ArticleSlug, type Page } from "./routes"

const META_KEYS = {
  "": "home",
  tarifs: "pricing",
  exemples: "examples",
  aide: "help",
  cgu: "terms",
  confidentialite: "privacy",
  mentions: "notice",
} as const

export function pageMetadata(locale: Locale, page: Page): Metadata {
  const m = siteMessages[locale]
  const { title, description } = page.startsWith("aide/")
    ? articleMeta(locale, page.slice("aide/".length) as ArticleSlug)
    : m.meta[META_KEYS[page as keyof typeof META_KEYS]]
  const url = href(locale, page)
  return {
    metadataBase: new URL(SITE_URL),
    title,
    description,
    alternates: {
      canonical: url,
      languages: { fr: href("fr", page), en: href("en", page), "x-default": href("fr", page) },
    },
    openGraph: { title, description, url, siteName: m.meta.siteName, locale, type: "website", images: [cover.src] },
    twitter: { card: "summary_large_image" },
  }
}

function articleMeta(locale: Locale, slug: ArticleSlug) {
  const article = siteMessages[locale].help.articles[slug]
  return { title: `${article.title} · Butiki`, description: article.summary }
}
