import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import type { ReactNode } from "react"
import { CONTACT, TRIAL_DAYS } from "../lib/config"
import { href } from "../lib/routes"
import { fill } from "../lib/text"

const TOKEN = /\[\[(.+?)\]\]|\[(.+?)\]\((.+?)\)|\*\*(.+?)\*\*/g
const linkClass = "font-medium text-primary-ink underline-offset-2 hover:underline"

/**
 * Texte long des dictionnaires : [lien](adresse), **gras** et [[information à compléter]].
 * Un lien commençant par « / » mène à une page du site, dans la même langue.
 */
export function Rich({ locale, text }: { locale: Locale; text: string }) {
  const source = fill(text, { ...CONTACT, days: TRIAL_DAYS })
  const out: ReactNode[] = []
  let last = 0
  for (const match of source.matchAll(TOKEN)) {
    const [all, todo, label, url, strong] = match
    out.push(source.slice(last, match.index))
    last = match.index + all.length
    if (todo) {
      out.push(
        <mark key={last} className="rounded bg-warning-soft px-1 text-warning">
          [{fill(siteMessages[locale].legal.toComplete, { what: todo })}]
        </mark>,
      )
    } else if (url) {
      out.push(
        url.startsWith("/") ? (
          <a key={last} href={href(locale, url)} className={linkClass}>
            {label}
          </a>
        ) : url.startsWith("http") ? (
          <a key={last} href={url} target="_blank" rel="noreferrer" className={linkClass}>
            {label}
          </a>
        ) : (
          <a key={last} href={url} className={linkClass}>
            {label}
          </a>
        ),
      )
    } else {
      out.push(
        <strong key={last} className="font-medium">
          {strong}
        </strong>,
      )
    }
  }
  out.push(source.slice(last))
  return <>{out}</>
}
