import type { Metadata } from "next"
import { getLocale, getTranslations } from "next-intl/server"
import type { ReactNode } from "react"
import "./globals.css"

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.meta")
  return { title: t("title"), description: t("description") }
}

export default async function RootLayout({ children }: { children: ReactNode }) {
  // Tout est traduit côté serveur : pas de bibliothèque de traduction dans le JS du navigateur (voir lib/labels.ts).
  const locale = await getLocale()
  return (
    <html lang={locale}>
      <body className="min-h-svh bg-background text-foreground antialiased">{children}</body>
    </html>
  )
}
