import { getLocale } from "next-intl/server"
import type { ReactNode } from "react"

/** Document des deux mises en page racines (site et boutiques), dans la langue de la page. */
export async function HtmlDocument({ children }: { children: ReactNode }) {
  // Tout est traduit côté serveur : pas de bibliothèque de traduction dans le JS du navigateur (voir lib/labels.ts).
  const locale = await getLocale()
  return (
    <html lang={locale}>
      <body className="min-h-svh bg-background text-foreground antialiased">{children}</body>
    </html>
  )
}
