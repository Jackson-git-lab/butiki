import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { COUNTRIES } from "@butiki/ui/lib/countries"
import { cn } from "@butiki/ui/lib/utils"
import {
  CheckmarkBadge01Icon,
  Coins01Icon,
  IdentityCardIcon,
  LanguageCircleIcon,
  Megaphone01Icon,
  SecurityCheckIcon,
  ShieldUserIcon,
  SmartPhone01Icon,
  Wifi01Icon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { SIGN_UP_URL, TRIAL_DAYS } from "../lib/config"
import { photos } from "../lib/images"
import { PLANS } from "../lib/plans"
import { href } from "../lib/routes"
import { fill } from "../lib/text"
import { Appear } from "./appear"
import { Faq } from "./faq"
import { Features } from "./features"
import { PlanCards } from "./plan-cards"
import { Browser, CheckoutCard, HeroStage, price, StoreScreen, TEMPLATE_IDS } from "./screens"
import { Soon } from "./soon"
import { focusRing, sectionTitle } from "./styles"
import { TemplatesShowcase } from "./templates-showcase"

export function Home({ locale }: { locale: Locale }) {
  const { home: t, common, plans } = siteMessages[locale]
  const values = { days: TRIAL_DAYS }
  return (
    <>
      {/* Promesse : une photo, un titre, une action. */}
      <section aria-labelledby="hero" className="relative isolate -mt-16 overflow-hidden">
        <div
          aria-hidden
          className="pointer-events-none absolute inset-x-0 top-0 -z-10 h-[760px] overflow-hidden bg-[#141019] md:h-[820px]"
        >
          <img
            src={photos.cover}
            alt=""
            fetchPriority="high"
            className="hero-bg size-full object-cover object-[60%_50%]"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-black/55 to-black/35 md:bg-gradient-to-r md:from-black/80 md:via-black/50 md:to-black/15" />
          <div className="absolute inset-x-0 bottom-0 h-40 bg-gradient-to-b from-transparent to-background" />
        </div>
        <div className="mx-auto flex max-w-6xl flex-col items-start gap-6 px-4 pt-32 text-white md:px-8 md:pt-44">
          <h1
            id="hero"
            className="hero-title max-w-3xl text-[2.75rem] leading-[1.02] font-semibold tracking-[-0.035em] text-balance md:text-[5rem]"
          >
            {t.hero.title}
          </h1>
          <p className="hero-sub max-w-xl text-lg text-pretty text-white/85 md:text-xl md:leading-[1.5]">
            {t.hero.subtitle}
          </p>
          <div className="hero-sub mt-2 flex flex-col gap-4 sm:flex-row sm:items-center sm:gap-6">
            <Button
              asChild
              size="lg"
              className="h-13 rounded-full bg-white px-8 text-base text-[#1d1d1f] hover:bg-white/90"
            >
              <a href={SIGN_UP_URL}>{common.createShop}</a>
            </Button>
            <a
              href={href(locale, "exemples")}
              className={cn(
                "inline-flex min-h-11 items-center self-start border-b border-white/50 text-base font-medium text-white hover:border-white sm:self-auto",
                focusRing,
              )}
            >
              {t.hero.examples}
            </a>
          </div>
          <p className="hero-sub text-sm text-white/70">
            {fill(t.hero.note, { days: TRIAL_DAYS, price: price(PLANS[0].price) })}
          </p>
        </div>
        <div className="relative mx-auto mt-16 max-w-6xl px-4 pb-20 md:mt-20 md:px-8 md:pb-28">
          <HeroStage locale={locale} />
        </div>
      </section>

      <section aria-labelledby="pays" className="border-y border-border/60 bg-card">
        <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-8 md:flex-row md:items-center md:gap-10 md:px-8">
          <div className="flex shrink-0 flex-col gap-1 md:max-w-56">
            <h2 id="pays" className="text-sm font-semibold">
              {fill(t.countries.title, { count: COUNTRIES.length })}
            </h2>
            <p className="text-xs text-muted-foreground">{t.countries.note}</p>
          </div>
          <ul className="flex flex-wrap gap-x-5 gap-y-2 text-sm text-muted-foreground">
            {countries(locale).map((c) => (
              <li key={c.code} className="flex items-center gap-1.5">
                <span className="font-medium text-foreground">{c.name}</span>
                <span className="tabular">{c.currencyLabel}</span>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section id="fonctionnement" aria-labelledby="how" className="scroll-mt-20">
        <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-20 md:px-8 md:py-28">
          <Appear>
            <h2 id="how" className={cn("max-w-2xl", sectionTitle)}>
              {t.steps.title}
            </h2>
          </Appear>
          <ol className="grid gap-10 md:grid-cols-3 md:gap-8">
            {t.steps.items.map((step, i) => (
              <Appear
                as="li"
                key={step.title}
                delay={i * 90}
                className="flex flex-col gap-3 border-t border-foreground/15 pt-6"
              >
                <span className="text-sm font-semibold text-muted-foreground tabular">
                  {fill(t.steps.label, { number: i + 1 })}
                </span>
                <h3 className="text-2xl font-semibold tracking-[-0.02em]">{step.title}</h3>
                <p className="text-pretty text-muted-foreground">{step.text}</p>
              </Appear>
            ))}
          </ol>
        </div>
      </section>

      <section
        id="modeles"
        aria-labelledby="tpl"
        className="scroll-mt-20 overflow-hidden bg-[#1d1d1f] text-white dark:bg-card"
      >
        <div className="mx-auto flex max-w-6xl flex-col gap-10 px-4 py-20 md:px-8 md:py-28">
          <Appear className="flex flex-col gap-4 md:max-w-2xl">
            <h2 id="tpl" className={sectionTitle}>
              {t.templates.title}
            </h2>
            <p className="text-lg text-pretty text-white/70">{t.templates.text}</p>
          </Appear>
          <TemplatesShowcase
            label={t.templates.tabsLabel}
            points={t.templates.points}
            link={{ href: href(locale, "exemples"), label: t.templates.link }}
            items={TEMPLATE_IDS.map((id) => ({
              id,
              ...t.templates.items[id],
              screen: (
                <Browser>
                  <StoreScreen locale={locale} template={id} />
                </Browser>
              ),
            }))}
          />
        </div>
      </section>

      <section id="paiements" aria-labelledby="pay" className="scroll-mt-20">
        <div className="mx-auto grid max-w-6xl gap-12 px-4 py-20 md:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] md:items-center md:gap-16 md:px-8 md:py-28">
          <Appear className="flex flex-col gap-5">
            <h2 id="pay" className={sectionTitle}>
              {t.payments.title}
            </h2>
            <p className="text-lg text-pretty text-muted-foreground">{t.payments.text}</p>
            <ul className="mt-2 flex flex-col divide-y divide-border/70 border-y border-border/70">
              {(["cod", "wave", "card"] as const).map((key) => {
                const method = t.payments.methods[key]
                return (
                  <li key={key} className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-0.5 py-3.5">
                    <h3 className="flex items-center gap-2 font-semibold">
                      {method.name}
                      {key !== "cod" && <Soon label={common.soon} />}
                    </h3>
                    <span className="text-xs text-muted-foreground">{method.note}</span>
                    <p className="w-full text-sm text-pretty text-muted-foreground">{method.text}</p>
                  </li>
                )
              })}
            </ul>
          </Appear>
          <Appear delay={120}>
            <CheckoutCard locale={locale} />
          </Appear>
        </div>
      </section>

      <section aria-labelledby="features" className="bg-card/60">
        <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-20 md:px-8 md:py-28">
          <Appear>
            <h2 id="features" className={cn("max-w-2xl", sectionTitle)}>
              {t.features.title}
            </h2>
          </Appear>
          <Features locale={locale} />
        </div>
      </section>

      <Trust locale={locale} />

      <section
        aria-labelledby="local"
        className="mx-auto flex max-w-6xl flex-col gap-12 border-t border-border/60 px-4 py-20 md:px-8 md:py-28"
      >
        <h2 id="local" className={cn("max-w-2xl", sectionTitle)}>
          {t.local.title}
        </h2>
        <ul className="grid gap-8 sm:grid-cols-2 lg:grid-cols-4">
          {(
            [
              [Wifi01Icon, t.local.fast],
              [SmartPhone01Icon, t.local.phone],
              [Coins01Icon, t.local.currency],
              [LanguageCircleIcon, t.local.language],
            ] as const
          ).map(([icon, item]) => (
            <li key={item.title} className="flex flex-col gap-2">
              <HugeiconsIcon icon={icon} strokeWidth={1.6} className="size-7 text-primary-ink" />
              <h3 className="mt-1 text-lg font-semibold">{item.title}</h3>
              <p className="text-pretty text-muted-foreground">{item.text}</p>
            </li>
          ))}
        </ul>
      </section>

      <section id="tarifs" aria-labelledby="plans" className="scroll-mt-20 border-y border-border/60 bg-card">
        <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-20 md:px-8 md:py-28">
          <div className="flex flex-col gap-4">
            <h2 id="plans" className={sectionTitle}>
              {t.pricing.title}
            </h2>
            <p className="max-w-xl text-lg text-pretty text-muted-foreground">{fill(t.pricing.text, values)}</p>
          </div>
          <PlanCards locale={locale} features heading="h3" />
          <p className="text-sm text-muted-foreground">
            {t.pricing.note}{" "}
            <a
              href={href(locale, "tarifs")}
              className="font-medium text-primary-ink underline-offset-2 hover:underline"
            >
              {plans.compareLink}
            </a>
          </p>
        </div>
      </section>

      <section
        id="questions"
        aria-labelledby="faq"
        className="mx-auto grid max-w-6xl scroll-mt-20 gap-10 px-4 py-20 md:grid-cols-[minmax(0,0.8fr)_minmax(0,1.2fr)] md:px-8 md:py-28"
      >
        <div className="flex flex-col gap-4">
          <h2 id="faq" className={sectionTitle}>
            {t.faq.title}
          </h2>
          <p className="text-muted-foreground">
            {t.faq.more}{" "}
            <a href={href(locale, "aide")} className="font-medium text-primary-ink underline-offset-2 hover:underline">
              {siteMessages[locale].help.title}
            </a>
          </p>
        </div>
        <Faq items={t.faq.items} values={values} />
      </section>

      <section aria-labelledby="cta" className="px-4 pb-16 md:px-8 md:pb-24">
        <div className="relative isolate mx-auto flex max-w-6xl flex-col items-start gap-6 overflow-hidden rounded-[2rem] bg-[#1d1d1f] px-6 py-16 text-white md:px-14 md:py-24">
          <img
            src={photos.heroGrocery}
            alt=""
            loading="lazy"
            className="absolute inset-0 -z-10 size-full object-cover object-[70%_50%]"
          />
          <div aria-hidden className="absolute inset-0 -z-10 bg-gradient-to-r from-black/85 via-black/60 to-black/20" />
          <h2
            id="cta"
            className="max-w-xl text-[2.25rem] leading-[1.02] font-semibold tracking-[-0.035em] text-balance md:text-[3.75rem]"
          >
            {t.cta.title}
          </h2>
          <p className="max-w-lg text-lg text-pretty text-white/80">{fill(t.cta.text, values)}</p>
          <Button
            asChild
            size="lg"
            className="h-13 rounded-full bg-white px-8 text-base text-[#1d1d1f] hover:bg-white/90"
          >
            <a href={SIGN_UP_URL}>{common.createShop}</a>
          </Button>
        </div>
      </section>
    </>
  )
}

/** Les pays du référentiel, nommés dans la langue de la page. */
function countries(locale: Locale) {
  if (locale === "fr") return COUNTRIES
  const names = new Intl.DisplayNames(locale, { type: "region" })
  return COUNTRIES.map((c) => ({ ...c, name: names.of(c.code) ?? c.name }))
}

function Trust({ locale }: { locale: Locale }) {
  const { home, common } = siteMessages[locale]
  const t = home.trust
  const items = [
    { icon: SecurityCheckIcon, ...t.google, soon: false },
    { icon: IdentityCardIcon, ...t.verified, soon: true },
    { icon: ShieldUserIcon, ...t.fake, soon: true },
    { icon: Megaphone01Icon, ...t.reports, soon: true },
  ]
  return (
    <section
      id="securite"
      aria-labelledby="trust"
      className="mx-auto flex max-w-6xl scroll-mt-20 flex-col gap-12 px-4 py-20 md:px-8 md:py-28"
    >
      <div className="grid gap-10 md:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] md:items-end">
        <Appear>
          <h2 id="trust" className={sectionTitle}>
            {t.title}
          </h2>
        </Appear>
        <Appear delay={100}>
          <p className="text-lg text-pretty text-muted-foreground">{t.text}</p>
        </Appear>
      </div>
      <ul className="grid gap-x-12 gap-y-8 sm:grid-cols-2">
        {items.map((x, i) => (
          <Appear as="li" key={x.title} delay={i * 80} className="flex gap-4 border-t border-foreground/15 pt-6">
            <HugeiconsIcon icon={x.icon} strokeWidth={1.7} className="mt-0.5 size-6 shrink-0 text-primary-ink" />
            <div className="flex flex-col gap-1.5">
              <h3 className="flex flex-wrap items-center gap-2 text-lg font-semibold tracking-tight">
                {x.title}
                {x.soon && <Soon label={common.soon} />}
              </h3>
              <p className="text-pretty text-muted-foreground">{x.text}</p>
            </div>
          </Appear>
        ))}
      </ul>
      <Appear className="flex flex-wrap items-center gap-3 text-sm text-muted-foreground">
        <Badge variant="success" className="h-auto rounded-full px-3 py-1.5">
          <HugeiconsIcon icon={CheckmarkBadge01Icon} strokeWidth={2} />
          {t.badge}
        </Badge>
        <Soon label={common.soon} />
        {t.badgeNote}
      </Appear>
    </section>
  )
}
