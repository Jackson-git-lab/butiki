import type { MetadataRoute } from "next"
import { SITE_URL } from "../lib/config"
import { href, PAGES } from "../lib/routes"

export const dynamic = "force-static"

export default function sitemap(): MetadataRoute.Sitemap {
  return PAGES.flatMap((page) => {
    const languages = { fr: `${SITE_URL}${href("fr", page)}`, en: `${SITE_URL}${href("en", page)}` }
    return Object.values(languages).map((url) => ({ url, alternates: { languages } }))
  })
}
