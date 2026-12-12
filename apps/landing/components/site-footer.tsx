import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { Logo } from "@butiki/ui/components/logo"
import { SIGN_IN_URL } from "../lib/config"
import { href, type Page } from "../lib/routes"

/** Pied de page, commun à toutes les pages. */
export function SiteFooter({ locale, page }: { locale: Locale; page: Page }) {
  const { footer: t, common } = siteMessages[locale]
  const other: Locale = locale === "fr" ? "en" : "fr"
  const columns = [
    {
      title: t.product,
      links: [
        [href(locale, "#fonctionnement"), t.how],
        [href(locale, "tarifs"), t.pricing],
        [href(locale, "exemples"), t.examples],
      ],
    },
    {
      title: t.helpTitle,
      links: [
        [href(locale, "#questions"), t.faq],
        [href(locale, "aide"), t.helpCentre],
        [SIGN_IN_URL, common.signIn],
      ],
    },
    {
      title: t.legalTitle,
      links: [
        [href(locale, "cgu"), t.terms],
        [href(locale, "confidentialite"), t.privacy],
        [href(locale, "mentions"), t.notice],
      ],
    },
  ]
  return (
    <footer className="border-t border-border/60 bg-card">
      <div className="mx-auto grid max-w-6xl gap-8 px-4 py-12 text-sm sm:grid-cols-2 md:grid-cols-4 md:px-8">
        <div className="flex flex-col gap-3">
          <Logo className="h-6 self-start" title="Butiki" />
          <p className="text-muted-foreground">{t.tagline}</p>
          <a
            href={href(other, page)}
            hrefLang={other}
            lang={other}
            className="inline-flex min-h-8 items-center self-start font-medium underline underline-offset-4"
          >
            {common.otherLanguage}
          </a>
        </div>
        {columns.map((column) => (
          <nav key={column.title} aria-label={column.title} className="flex flex-col gap-0.5">
            <p className="mb-1 font-medium">{column.title}</p>
            {column.links.map(([to, label]) => (
              <a
                key={label}
                href={to}
                className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground"
              >
                {label}
              </a>
            ))}
          </nav>
        ))}
      </div>
      <div className="border-t border-border/60">
        <div className="mx-auto flex max-w-6xl flex-col gap-2 px-4 py-5 text-xs text-muted-foreground md:flex-row md:justify-between md:px-8">
          <p>
            {t.madeBy}{" "}
            <a
              href="https://github.com/Jackson-git-lab"
              target="_blank"
              rel="noreferrer"
              className="inline-flex min-h-6 items-center font-medium text-foreground underline-offset-2 hover:underline"
            >
              Koffi Koffi Jacques-son
            </a>
            .
          </p>
          <p className="max-w-xl md:text-right">{t.trademarks}</p>
        </div>
      </div>
    </footer>
  )
}
