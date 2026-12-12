import { siteMessages } from "@butiki/i18n/site"
import { Logo } from "@butiki/ui/components/logo"
import { Button } from "@butiki/ui/components/ui/button"
import type { Metadata } from "next"
import "./globals.css"

export const metadata: Metadata = { title: `${siteMessages.fr.notFound.title} · Butiki` }

/** Servie pour toute adresse inconnue : la langue n'est pas connue, les deux sont proposées. */
export default function GlobalNotFound() {
  return (
    <html lang="fr">
      <body className="min-h-svh bg-background text-foreground antialiased">
        <main className="mx-auto flex max-w-xl flex-col items-start gap-6 px-4 py-16">
          <Logo className="h-7" title="Butiki" />
          {(["fr", "en"] as const).map((locale) => (
            <div key={locale} lang={locale} className="flex flex-col items-start gap-3">
              <p className="text-2xl font-semibold">{siteMessages[locale].notFound.title}</p>
              <Button asChild variant="outline" className="h-11 rounded-full px-5">
                <a href={locale === "fr" ? "/" : "/en/"}>{siteMessages[locale].notFound.back}</a>
              </Button>
            </div>
          ))}
        </main>
      </body>
    </html>
  )
}
