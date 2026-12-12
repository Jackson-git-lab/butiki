"use client"

import { cn } from "@butiki/ui/lib/utils"
import { Cancel01Icon, CheckmarkCircle02Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useState } from "react"
import { Soon } from "./soon"
import { focusRing } from "./styles"

type Labels = { shown: string; caption: string; feature: string; included: string; excluded: string; soon: string }
type Group = { name: string; rows: Array<{ label: string; soon: boolean; cells: Array<boolean | string> }> }

/** Sur mobile, une seule offre à la fois face aux libellés : le tableau reste lisible sans défiler de côté. */
export function CompareTable({
  labels,
  plans,
  groups,
}: {
  labels: Labels
  plans: Array<{ name: string; price: string }>
  groups: Group[]
}) {
  const [shown, setShown] = useState(1)
  const hide = (i: number) => (i === shown ? "" : "hidden md:table-cell")
  return (
    <>
      <div role="group" aria-label={labels.shown} className="flex rounded-full bg-muted p-1 md:hidden">
        {plans.map((p, i) => (
          <button
            key={p.name}
            type="button"
            aria-pressed={shown === i}
            onClick={() => setShown(i)}
            className={cn(
              "h-10 flex-1 rounded-full text-sm font-medium transition-colors",
              focusRing,
              shown === i ? "bg-card shadow-card" : "text-muted-foreground",
            )}
          >
            {p.name}
          </button>
        ))}
      </div>
      <table className="w-full text-left">
        <caption className="sr-only">{labels.caption}</caption>
        <thead>
          <tr className="border-b border-border">
            <th scope="col" className="w-[55%] py-3 pr-4 md:w-[40%]">
              <span className="sr-only">{labels.feature}</span>
            </th>
            {plans.map((p, i) => (
              <th key={p.name} scope="col" className={cn("px-2 py-3 text-center", hide(i))}>
                <span className="block font-semibold">{p.name}</span>
                <span className="block text-sm font-normal text-muted-foreground tabular">{p.price}</span>
              </th>
            ))}
          </tr>
        </thead>
        {groups.map((g) => (
          <tbody key={g.name}>
            <tr>
              <th colSpan={4} scope="colgroup" className="pt-7 pb-2 text-sm font-semibold">
                {g.name}
              </th>
            </tr>
            {g.rows.map((row) => (
              <tr key={row.label} className="border-b border-border/60">
                <th scope="row" className="py-3 pr-4 text-sm font-normal">
                  {row.label} {row.soon && <Soon label={labels.soon} />}
                </th>
                {row.cells.map((value, i) => (
                  <td key={i} className={cn("px-2 py-3 text-center", hide(i))}>
                    {value === true ? (
                      <span className="inline-flex text-primary-ink">
                        <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5" />
                        <span className="sr-only">{labels.included}</span>
                      </span>
                    ) : value === false ? (
                      <span className="inline-flex text-muted-foreground/70">
                        <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-4" />
                        <span className="sr-only">{labels.excluded}</span>
                      </span>
                    ) : (
                      <span className="text-sm">{value}</span>
                    )}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        ))}
      </table>
    </>
  )
}
