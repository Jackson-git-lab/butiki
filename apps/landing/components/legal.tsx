import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { InformationCircleIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { href } from "../lib/routes"
import { Rich } from "./rich"

export type LegalKind = "terms" | "privacy" | "notice"
const PAGES = { terms: "cgu", privacy: "confidentialite", notice: "mentions" } as const

type Block = { p?: string; small?: string; list?: string[] }

/** Conditions, confidentialité et mentions : des projets de texte, signalés comme tels. */
export function Legal({ locale, kind }: { locale: Locale; kind: LegalKind }) {
  const t = siteMessages[locale].legal
  const sections: Array<{ title: string; blocks: Block[] }> = t[kind].sections
  return (
    <article className="mx-auto flex max-w-2xl flex-col gap-8 px-4 py-10 md:py-14">
      <header className="flex flex-col gap-3">
        <h1 className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.035em] md:text-[3rem]">
          {t[kind].title}
        </h1>
        <p role="note" className="flex gap-3 rounded-2xl bg-warning-soft px-4 py-3 text-sm text-warning">
          <HugeiconsIcon icon={InformationCircleIcon} strokeWidth={2} className="mt-0.5 size-5 shrink-0" />
          <span>
            <span className="font-semibold">{t.draftStrong}</span> {t.draftText}
          </span>
        </p>
        <nav aria-label={t.other} className="flex flex-wrap gap-x-4 text-sm">
          {(Object.keys(PAGES) as LegalKind[])
            .filter((k) => k !== kind)
            .map((k) => (
              <a
                key={k}
                href={href(locale, PAGES[k])}
                className="inline-flex min-h-8 items-center font-medium text-primary-ink underline-offset-2 hover:underline"
              >
                {t[k].title}
              </a>
            ))}
        </nav>
      </header>
      {sections.map((section) => (
        <section key={section.title} className="flex flex-col gap-3">
          <h2 className="text-xl font-semibold tracking-tight">{section.title}</h2>
          <div className="flex flex-col gap-3 leading-relaxed wrap-anywhere text-foreground/90">
            {section.blocks.map((block, i) =>
              block.list ? (
                <ul key={i} className="flex list-disc flex-col gap-1 pl-5">
                  {block.list.map((item) => (
                    <li key={item}>
                      <Rich locale={locale} text={item} />
                    </li>
                  ))}
                </ul>
              ) : (
                <p key={i} className={block.small ? "text-sm text-muted-foreground" : undefined}>
                  <Rich locale={locale} text={block.p ?? block.small ?? ""} />
                </p>
              ),
            )}
          </div>
        </section>
      ))}
      <p className="text-sm text-muted-foreground">{t.version}</p>
    </article>
  )
}
