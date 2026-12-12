import type { ReactNode } from "react"
import { resolveRoute } from "../../lib/routes"
import "../globals.css"

// Thème appliqué avant l'affichage, pour éviter un éclair clair en mode sombre (même clé que ThemeToggle).
const THEME = `try{var t=localStorage.getItem("butiki-theme");if(t==="dark"||(!t&&matchMedia("(prefers-color-scheme: dark)").matches))document.documentElement.classList.add("dark")}catch(e){}`

export default async function SiteLayout({
  children,
  params,
}: {
  children: ReactNode
  params: Promise<{ path?: string[] }>
}) {
  const { path } = await params
  return (
    <html lang={resolveRoute(path)?.locale ?? "fr"} data-scroll-behavior="smooth" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME }} />
      </head>
      <body className="min-h-svh bg-background text-foreground antialiased">{children}</body>
    </html>
  )
}
