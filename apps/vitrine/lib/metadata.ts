import type { Metadata } from "next"
import { getTranslations } from "next-intl/server"

/** Titre et description par défaut, remplacés par ceux de la boutique ou de la page. */
export async function defaultMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.meta")
  return { title: t("title"), description: t("description") }
}
