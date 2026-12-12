"use client"

import { Search01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useState } from "react"
import { fill } from "../lib/text"
import { ArticleList, type ArticleLink } from "./article-list"

type Labels = { placeholder: string; label: string; one: string; other: string; none: string }

/** Sans accents ni majuscules : « telephone » trouve « téléphone ». */
const plain = (text: string) =>
  text
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "")
    .toLowerCase()

export function HelpSearch({ labels, articles }: { labels: Labels; articles: ArticleLink[] }) {
  const [query, setQuery] = useState("")
  const term = plain(query.trim())
  const results = term ? articles.filter((a) => plain(`${a.title} ${a.summary}`).includes(term)) : []
  return (
    <>
      <div className="relative">
        <HugeiconsIcon
          icon={Search01Icon}
          strokeWidth={2}
          className="pointer-events-none absolute top-1/2 left-4 size-5 -translate-y-1/2 text-muted-foreground"
        />
        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder={labels.placeholder}
          aria-label={labels.label}
          className="h-13 w-full rounded-full bg-background pr-4 pl-12 text-base shadow-[inset_0_0_0_1px_var(--border)] outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50"
        />
      </div>
      <div aria-live="polite" className="flex flex-col gap-1">
        {term && (
          <>
            <p className="text-sm text-muted-foreground">
              {results.length
                ? fill(results.length > 1 ? labels.other : labels.one, { count: results.length })
                : fill(labels.none, { query: query.trim() })}
            </p>
            <ArticleList items={results} />
          </>
        )}
      </div>
    </>
  )
}
