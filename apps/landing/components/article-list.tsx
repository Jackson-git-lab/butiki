import { cn } from "@butiki/ui/lib/utils"
import { ArrowRight01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { focusRing } from "./styles"

export type ArticleLink = { href: string; title: string; summary: string }

export function ArticleList({ items, compact }: { items: ArticleLink[]; compact?: boolean }) {
  return (
    <ul className="flex flex-col">
      {items.map((a) => (
        <li key={a.href}>
          <a
            href={a.href}
            className={cn("group flex items-center gap-3 rounded-lg py-2.5 hover:text-primary-ink", focusRing)}
          >
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="font-medium">{a.title}</span>
              {!compact && <span className="text-sm text-muted-foreground">{a.summary}</span>}
            </span>
            <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 shrink-0 text-muted-foreground" />
          </a>
        </li>
      ))}
    </ul>
  )
}
