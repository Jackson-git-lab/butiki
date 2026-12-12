// Textes du site public, à part : les longues pages légales et d'aide ne partent pas avec les autres applications.
import en from "../messages/site.en.json"
import fr from "../messages/site.fr.json"
import type { Locale } from "./index"

/** Comme pour les autres textes, le français sert de référence. */
export type SiteMessages = typeof fr
export const siteMessages: Record<Locale, SiteMessages> = { fr, en }
