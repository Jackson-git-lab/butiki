import type { ReactNode } from "react"
import { HtmlDocument } from "../../components/html-document"
import { defaultMetadata } from "../../lib/metadata"
import "../globals.css"

export const generateMetadata = defaultMetadata

export default function SiteLayout({ children }: { children: ReactNode }) {
  return <HtmlDocument>{children}</HtmlDocument>
}
