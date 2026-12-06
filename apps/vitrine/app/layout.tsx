import type { Metadata } from "next"
import type { ReactNode } from "react"
import "./globals.css"

export const metadata: Metadata = {
  title: "Boutique Butiki",
  description: "Boutique en ligne créée avec Butiki.",
}

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="fr">
      <body className="min-h-svh bg-background text-foreground antialiased">{children}</body>
    </html>
  )
}
