import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { Button } from "@butiki/ui/components/ui/button"
import { Tick02Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { SIGN_UP_URL } from "../lib/config"
import { PLANS } from "../lib/plans"
import { price } from "./screens"
import { Soon } from "./soon"

export function PlanCards({
  locale,
  features,
  heading: Heading,
}: {
  locale: Locale
  features?: boolean
  heading: "h2" | "h3"
}) {
  const { plans: t, common } = siteMessages[locale]
  return (
    <ul className="grid border-t border-foreground/15 md:grid-cols-3 md:divide-x md:divide-border/70">
      {PLANS.map((plan, i) => {
        const p = t[plan.id]
        return (
          <li
            key={plan.id}
            className="flex flex-col gap-5 border-b border-border/70 py-8 md:border-b-0 md:px-8 md:first:pl-0 md:last:pr-0"
          >
            <div className="flex flex-col gap-1">
              <Heading className="text-xl font-semibold">{p.name}</Heading>
              <p className="text-muted-foreground">{p.summary}</p>
            </div>
            <div className="flex flex-col gap-1">
              <p className="flex flex-wrap items-baseline gap-x-1.5 gap-y-1">
                <span className="text-[2.25rem] leading-none font-semibold tracking-[-0.03em] tabular">
                  {price(plan.price)}
                </span>
                <span className="text-muted-foreground">{t.perMonth}</span>
              </p>
              <p className="text-xs text-muted-foreground">{t.planned}</p>
            </div>
            {features && (
              <ul className="flex flex-1 flex-col gap-2.5">
                {[
                  ...p.features.map((label) => [label, false] as const),
                  ...p.soon.map((label) => [label, true] as const),
                ].map(([label, soon]) => (
                  <li key={label} className="flex gap-2.5 text-sm">
                    <HugeiconsIcon
                      icon={Tick02Icon}
                      strokeWidth={2}
                      className="mt-px size-[18px] shrink-0 text-muted-foreground"
                    />
                    <span>
                      {label} {soon && <Soon label={common.soon} />}
                    </span>
                  </li>
                ))}
              </ul>
            )}
            <Button
              asChild
              size="lg"
              variant={i === 0 ? "default" : "outline"}
              className="mt-auto h-11 self-start rounded-full px-6 text-[15px]"
            >
              <a href={SIGN_UP_URL}>{t.cta}</a>
            </Button>
          </li>
        )
      })}
    </ul>
  )
}
