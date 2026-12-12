import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { TRIAL_DAYS } from "../lib/config"
import { COMPARE, PLANS, type Cell } from "../lib/plans"
import { fill } from "../lib/text"
import { CompareTable } from "./compare-table"
import { Faq } from "./faq"
import { PlanCards } from "./plan-cards"
import { price } from "./screens"
import { sectionTitle } from "./styles"

export function Pricing({ locale }: { locale: Locale }) {
  const m = siteMessages[locale]
  const t = m.pricingPage
  const values = { days: TRIAL_DAYS }
  const cell = (value: Cell) =>
    typeof value === "boolean" ? value : typeof value === "number" ? String(value) : t.values[value]
  return (
    <>
      <section
        aria-labelledby="pricing-title"
        className="mx-auto flex max-w-6xl flex-col gap-10 px-4 pt-12 pb-16 md:px-8 md:pt-20"
      >
        <div className="flex max-w-2xl flex-col gap-4">
          <h1
            id="pricing-title"
            className="hero-title text-[2.75rem] leading-[1] font-semibold tracking-[-0.045em] text-balance md:text-[4.5rem]"
          >
            {t.title}
          </h1>
          <p className="text-lg text-pretty text-muted-foreground">{fill(t.text, values)}</p>
        </div>
        <PlanCards locale={locale} heading="h2" />
      </section>

      <section aria-labelledby="compare" className="border-y border-border/60 bg-card">
        <div className="mx-auto flex max-w-6xl flex-col gap-8 px-4 py-16 md:px-8">
          <h2 id="compare" className="text-[2rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[2.75rem]">
            {t.compare}
          </h2>
          <CompareTable
            labels={{
              shown: t.shown,
              caption: t.caption,
              feature: t.feature,
              included: t.included,
              excluded: t.excluded,
              soon: m.common.soon,
            }}
            plans={PLANS.map((p) => ({ name: m.plans[p.id].name, price: price(p.price) }))}
            groups={COMPARE.map((g) => ({
              name: t.groups[g.group],
              rows: g.rows.map((row) => ({
                label: t.rows[row.key],
                soon: "soon" in row && row.soon,
                cells: row.cells.map(cell),
              })),
            }))}
          />
        </div>
      </section>

      <section aria-labelledby="billing" className="mx-auto max-w-3xl px-4 py-16 md:px-8 md:py-24">
        <h2 id="billing" className={`mb-8 ${sectionTitle}`}>
          {t.billingTitle}
        </h2>
        <Faq items={t.billing} values={values} />
      </section>
    </>
  )
}
