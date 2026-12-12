import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { Button } from "@butiki/ui/components/ui/button"
import { cn } from "@butiki/ui/lib/utils"
import { CheckmarkCircle02Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { SIGN_UP_URL } from "../lib/config"
import { Appear } from "./appear"
import { Browser, Phone, StoreScreen, TEMPLATE_IDS } from "./screens"

/** Les trois modèles, présentés avec des boutiques marquées « Exemple ». */
export function Examples({ locale }: { locale: Locale }) {
  const { examplesPage: t, home, common } = siteMessages[locale]
  return (
    <>
      <section
        aria-labelledby="ex-title"
        className="mx-auto flex max-w-6xl flex-col gap-5 px-4 pt-16 pb-10 md:px-8 md:pt-24"
      >
        <h1
          id="ex-title"
          className="hero-title max-w-3xl text-[2.75rem] leading-[1] font-semibold tracking-[-0.045em] text-balance md:text-[4.5rem]"
        >
          {t.title}
        </h1>
        <p className="hero-sub max-w-2xl text-lg text-pretty text-foreground/75 md:text-xl">{t.text}</p>
      </section>
      <ul className="mx-auto flex max-w-6xl flex-col gap-6 px-4 pb-20 md:px-8 md:pb-28">
        {TEMPLATE_IDS.map((id, i) => {
          const template = home.templates.items[id]
          return (
            <Appear
              as="li"
              key={id}
              className={cn(
                "grid items-center gap-8 overflow-hidden rounded-[2rem] bg-card p-6 shadow-card md:grid-cols-[minmax(0,1.3fr)_minmax(0,1fr)] md:gap-12 md:p-10",
                i % 2 === 1 && "md:[&>div:first-child]:order-2",
              )}
            >
              <div className="relative pb-10" aria-hidden>
                <Browser className="w-[88%]">
                  <StoreScreen locale={locale} template={id} />
                </Browser>
                <div className="absolute right-0 bottom-0 w-[32%] max-w-[180px]">
                  <Phone>
                    <StoreScreen locale={locale} template={id} compact />
                  </Phone>
                </div>
              </div>
              <div className="flex flex-col gap-4">
                <span className="inline-flex self-start rounded-full bg-muted px-3 py-1 text-xs font-semibold">
                  {t.badge}
                </span>
                <h2 className="text-[2rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[2.5rem]">
                  {template.name}
                </h2>
                <p className="text-sm font-medium text-muted-foreground">{template.for}</p>
                <p className="text-lg text-pretty">{template.text}</p>
                <ul className="flex flex-col gap-2 text-muted-foreground">
                  {t.points[id].map((point) => (
                    <li key={point} className="flex items-start gap-2">
                      <HugeiconsIcon
                        icon={CheckmarkCircle02Icon}
                        strokeWidth={2}
                        className="mt-0.5 size-4 shrink-0 text-primary-ink"
                      />
                      {point}
                    </li>
                  ))}
                </ul>
                <Button asChild size="lg" className="mt-2 h-12 self-start rounded-full px-6">
                  <a href={SIGN_UP_URL}>{common.createShop}</a>
                </Button>
              </div>
            </Appear>
          )
        })}
      </ul>
    </>
  )
}
