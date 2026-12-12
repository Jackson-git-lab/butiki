import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { Button } from "@butiki/ui/components/ui/button"
import {
  CreditCardIcon,
  DeliveryTruck01Icon,
  InformationCircleIcon,
  Invoice01Icon,
  Mail01Icon,
  PackageIcon,
  Rocket01Icon,
  ShieldKeyIcon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { CONTACT } from "../lib/config"
import { ARTICLE_SLUGS, href, type ArticleSlug } from "../lib/routes"
import { ArticleList } from "./article-list"
import { HelpSearch } from "./help-search"
import { Rich } from "./rich"

const CATEGORIES = [
  { id: "start", icon: Rocket01Icon, articles: ["creer-sa-boutique", "publier-sa-boutique"] },
  { id: "products", icon: PackageIcon, articles: ["bonnes-photos", "tailles-et-coloris"] },
  { id: "orders", icon: DeliveryTruck01Icon, articles: ["traiter-une-commande", "zones-de-livraison"] },
  { id: "payments", icon: CreditCardIcon, articles: ["paiement-a-la-livraison", "paiement-wave"] },
  { id: "subscription", icon: Invoice01Icon, articles: ["offres-et-abonnement"] },
  { id: "security", icon: ShieldKeyIcon, articles: ["securite-compte"] },
] as const satisfies ReadonlyArray<{ id: string; icon: unknown; articles: readonly ArticleSlug[] }>

function link(locale: Locale, slug: ArticleSlug) {
  const { title, summary } = siteMessages[locale].help.articles[slug]
  return { href: href(locale, `aide/${slug}`), title, summary }
}

export function HelpCenter({ locale }: { locale: Locale }) {
  const t = siteMessages[locale].help
  return (
    <>
      <section aria-labelledby="help-title" className="border-b border-border/60 bg-card">
        <div className="mx-auto flex max-w-3xl flex-col gap-5 px-4 py-12 md:py-16">
          <h1
            id="help-title"
            className="hero-title text-[2.75rem] leading-[1] font-semibold tracking-[-0.045em] md:text-[4rem]"
          >
            {t.title}
          </h1>
          <HelpSearch
            labels={{
              placeholder: t.searchPlaceholder,
              label: t.searchLabel,
              one: t.countOne,
              other: t.countOther,
              none: t.noResults,
            }}
            articles={ARTICLE_SLUGS.map((slug) => link(locale, slug))}
          />
        </div>
      </section>
      <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-12 md:px-8 md:py-16">
        <ul className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
          {CATEGORIES.map((c) => (
            <li key={c.id} className="flex flex-col gap-3 rounded-3xl bg-card p-6 shadow-card">
              <span className="flex items-center gap-3">
                <span className="grid size-10 place-items-center rounded-xl bg-muted">
                  <HugeiconsIcon icon={c.icon} strokeWidth={1.8} className="size-5" />
                </span>
                <h2 className="text-lg font-semibold">{t.categories[c.id]}</h2>
              </span>
              <ArticleList items={c.articles.map((slug) => link(locale, slug))} compact />
            </li>
          ))}
        </ul>
        <Contact locale={locale} />
      </div>
    </>
  )
}

type Block = { p?: string; note?: string; steps?: string[] }

export function HelpArticle({ locale, slug }: { locale: Locale; slug: ArticleSlug }) {
  const t = siteMessages[locale].help
  const article = t.articles[slug]
  const blocks: Block[] = article.blocks
  const category = CATEGORIES.find((c) => (c.articles as readonly string[]).includes(slug))!
  const related = category.articles.filter((other) => other !== slug)
  return (
    <article className="mx-auto flex max-w-2xl flex-col gap-6 px-4 py-10 md:py-14">
      <nav aria-label={t.breadcrumb} className="text-sm text-muted-foreground">
        <a href={href(locale, "aide")} className="inline-flex min-h-8 items-center hover:text-foreground">
          {t.title}
        </a>
        <span aria-hidden> / </span>
        <span>{t.categories[category.id]}</span>
      </nav>
      <header className="flex flex-col gap-2">
        <h1 className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.035em] text-balance md:text-[3rem]">
          {article.title}
        </h1>
        <p className="text-lg text-muted-foreground">{article.summary}</p>
      </header>
      {blocks.map((b, i) =>
        b.steps ? (
          <ol key={i} className="flex flex-col gap-3">
            {b.steps.map((step, j) => (
              <li key={step} className="flex gap-3 text-[17px] leading-relaxed">
                <span
                  aria-hidden
                  className="mt-0.5 grid size-7 shrink-0 place-items-center rounded-full bg-foreground text-sm font-semibold text-background tabular"
                >
                  {j + 1}
                </span>
                <span>
                  <Rich locale={locale} text={step} />
                </span>
              </li>
            ))}
          </ol>
        ) : b.note ? (
          <p key={i} className="flex gap-3 rounded-2xl bg-info-soft px-4 py-3 text-info">
            <HugeiconsIcon icon={InformationCircleIcon} strokeWidth={2} className="mt-0.5 size-5 shrink-0" />
            <span>
              <Rich locale={locale} text={b.note} />
            </span>
          </p>
        ) : (
          <p key={i} className="text-[17px] leading-relaxed text-pretty">
            <Rich locale={locale} text={b.p ?? ""} />
          </p>
        ),
      )}
      {related.length > 0 && (
        <section aria-labelledby="related-help" className="mt-6 flex flex-col gap-2 border-t border-border/70 pt-6">
          <h2 id="related-help" className="font-semibold">
            {t.related}
          </h2>
          <ArticleList items={related.map((s) => link(locale, s))} compact />
        </section>
      )}
      <Contact locale={locale} />
    </article>
  )
}

function Contact({ locale }: { locale: Locale }) {
  const t = siteMessages[locale].help
  return (
    <section
      aria-labelledby="contact-support"
      className="flex flex-col items-start gap-3 rounded-3xl bg-muted px-6 py-8 md:flex-row md:items-center md:justify-between md:px-10"
    >
      <div className="flex flex-col gap-1">
        <h2 id="contact-support" className="text-xl font-semibold">
          {t.contactTitle}
        </h2>
        <p className="text-muted-foreground">{t.contactText}</p>
      </div>
      <Button asChild size="lg" variant="outline" className="h-12 rounded-full bg-card px-6 text-base">
        <a href={`mailto:${CONTACT.email}`}>
          <HugeiconsIcon icon={Mail01Icon} strokeWidth={2} />
          {t.contactButton}
        </a>
      </Button>
    </section>
  )
}
