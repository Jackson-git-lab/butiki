import type { ReactNode } from "react"
import { HtmlDocument } from "../../../components/html-document"
import { defaultMetadata } from "../../../lib/metadata"
import "../../globals.css"

export const generateMetadata = defaultMetadata

/**
 * Mise en page racine des boutiques : `slug` devient un paramètre racine, lu par i18n/request.ts pour rendre toute
 * la page dans la langue de la boutique. La boutique elle-même est chargée un niveau plus bas, dans (shop), pour
 * qu'une adresse sans boutique affiche la page 404.
 */
export default function ShopRootLayout({ children }: { children: ReactNode }) {
  return <HtmlDocument>{children}</HtmlDocument>
}
