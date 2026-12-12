"use client"

import { cn } from "@butiki/ui/lib/utils"
import { CheckmarkCircle02Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useState, type ReactNode } from "react"

/** Choix du modèle présenté. Les aperçus arrivent déjà rendus par le serveur. */
export function TemplatesShowcase({
  label,
  items,
  points,
  link,
}: {
  label: string
  items: Array<{ id: string; name: string; for: string; text: string; screen: ReactNode }>
  points: string[]
  link: { href: string; label: string }
}) {
  const [tab, setTab] = useState(items[0]!.id)
  const current = items.find((t) => t.id === tab)!
  return (
    <>
      <div role="group" aria-label={label} className="flex flex-wrap gap-2">
        {items.map((t) => (
          <button
            key={t.id}
            type="button"
            aria-pressed={tab === t.id}
            onClick={() => setTab(t.id)}
            className={cn(
              "h-11 rounded-full px-5 text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white",
              tab === t.id ? "bg-white text-[#1d1d1f]" : "bg-white/10 text-white hover:bg-white/15",
            )}
          >
            {t.name}
          </button>
        ))}
      </div>
      <div className="grid gap-10 md:grid-cols-[minmax(0,1.5fr)_minmax(0,1fr)] md:items-center">
        <div className="relative">
          {items.map((t) => (
            <div
              key={t.id}
              aria-hidden={t.id !== tab || undefined}
              className={cn(
                "transition-opacity duration-500 ease-[var(--ease-apple)]",
                t.id === tab ? "relative opacity-100" : "pointer-events-none absolute inset-0 opacity-0",
              )}
            >
              {t.screen}
            </div>
          ))}
        </div>
        <div className="flex flex-col gap-4" aria-live="polite">
          <p className="text-sm font-semibold text-white/60">{current.for}</p>
          <p className="text-2xl leading-snug font-medium text-pretty">{current.text}</p>
          <ul className="flex flex-col gap-2 text-white/75">
            {points.map((point) => (
              <li key={point} className="flex items-center gap-2">
                <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4 shrink-0 text-white" />
                {point}
              </li>
            ))}
          </ul>
          <a
            href={link.href}
            className="mt-2 inline-flex h-12 items-center self-start rounded-full bg-white px-6 font-semibold text-[#1d1d1f] transition-transform focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white active:scale-[0.98]"
          >
            {link.label}
          </a>
        </div>
      </div>
    </>
  )
}
