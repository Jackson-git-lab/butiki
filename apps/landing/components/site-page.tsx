import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import type { ArticleSlug, Page } from "../lib/routes"
import { Examples } from "./examples"
import { HelpArticle, HelpCenter } from "./help"
import { Home } from "./home"
import { Legal } from "./legal"
import { Pricing } from "./pricing"
import { SiteFooter } from "./site-footer"
import { SiteHeader } from "./site-header"

/** En-tête, contenu de la page demandée et pied de page. */
export function SitePage({ locale, page }: { locale: Locale; page: Page }) {
  const m = siteMessages[locale]
  return (
    <div className="flex min-h-svh flex-col overflow-x-clip bg-background">
      {/* L'en-tête ne reçoit que ses propres textes : le reste du dictionnaire ne part pas dans le navigateur. */}
      <SiteHeader locale={locale} page={page} labels={{ common: m.common, nav: m.nav }} />
      <main id="contenu" tabIndex={-1} className="flex-1 outline-none">
        <Content locale={locale} page={page} />
      </main>
      <SiteFooter locale={locale} page={page} />
    </div>
  )
}

function Content({ locale, page }: { locale: Locale; page: Page }) {
  if (page === "") return <Home locale={locale} />
  if (page === "tarifs") return <Pricing locale={locale} />
  if (page === "exemples") return <Examples locale={locale} />
  if (page === "aide") return <HelpCenter locale={locale} />
  if (page === "cgu") return <Legal locale={locale} kind="terms" />
  if (page === "confidentialite") return <Legal locale={locale} kind="privacy" />
  if (page === "mentions") return <Legal locale={locale} kind="notice" />
  return <HelpArticle locale={locale} slug={page.slice("aide/".length) as ArticleSlug} />
}
