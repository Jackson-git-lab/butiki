import { cn } from "@butiki/ui/lib/utils"
import { ArrowDown01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { fill } from "../lib/text"
import { focusRing } from "./styles"

export function Faq({
  items,
  values,
}: {
  items: ReadonlyArray<{ q: string; a: string }>
  values: Record<string, string | number>
}) {
  return (
    <div className="flex flex-col border-t border-border/70">
      {items.map(({ q, a }) => (
        <details key={q} className="group border-b border-border/70">
          <summary
            className={cn(
              "flex min-h-16 cursor-pointer list-none items-center gap-4 py-3 text-lg font-medium [&::-webkit-details-marker]:hidden",
              focusRing,
            )}
          >
            <span className="flex-1">{q}</span>
            <HugeiconsIcon
              icon={ArrowDown01Icon}
              strokeWidth={2}
              className="size-5 shrink-0 text-muted-foreground transition-transform duration-200 group-open:rotate-180"
            />
          </summary>
          <p className="pb-5 text-pretty text-muted-foreground">{fill(a, values)}</p>
        </details>
      ))}
    </div>
  )
}
