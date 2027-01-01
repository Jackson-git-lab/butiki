"use client"

import { useEffect, useId, useRef, useState, type KeyboardEvent } from "react"
import type { Messages } from "@butiki/i18n"
import { plural } from "../lib/labels"

export type SearchLabels = Messages["vitrine"]["search"] & { search: string }

interface Suggestion {
  productId: string
  name: string
}

const DEBOUNCE_MS = 200
const MIN_LENGTH = 2

const fold = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase()

/** Longueur du début du nom que le client a déjà tapé (« atti » dans « Attiéké »), sans tenir compte des accents ; 0 sinon. */
function matchLength(name: string, typed: string) {
  const wanted = fold(typed.trim())
  if (!wanted) return 0
  for (let end = 1; end <= name.length; end++) if (fold(name.slice(0, end)) === wanted) return end
  return 0
}

/**
 * Barre de recherche de la boutique : un formulaire qui fonctionne sans JavaScript (GET /produits?q=), enrichi de
 * suggestions pendant la saisie (champ de saisie avec liste, modèle ARIA « combobox » : flèches, Entrée, Échap).
 * Le code qui interroge l'API n'est téléchargé qu'à la première frappe ; si l'offre de la boutique n'inclut pas les
 * suggestions (403), la barre reste un simple champ.
 */
export function SearchBox({
  labels,
  locale,
  navigate = (url) => window.location.assign(url),
}: {
  labels: SearchLabels
  locale: string
  /** Remplaçable dans les tests : jsdom ne navigue pas. */
  navigate?: (url: string) => void
}) {
  const id = useId()
  const listId = `${id}-list`
  const [text, setText] = useState("")
  const [items, setItems] = useState<Suggestion[]>([])
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  const [message, setMessage] = useState("")
  const [announce, setAnnounce] = useState("")
  const available = useRef(true)
  const request = useRef(0)
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)

  useEffect(() => () => clearTimeout(timer.current), [])

  function close() {
    request.current++
    clearTimeout(timer.current)
    setOpen(false)
    setActive(-1)
  }

  function onInput(value: string) {
    setText(value)
    setMessage("")
    setActive(-1)
    clearTimeout(timer.current)
    const typed = value.trim()
    if (!available.current || typed.length < MIN_LENGTH) {
      close()
      setAnnounce("")
      return
    }
    const current = ++request.current
    timer.current = setTimeout(async () => {
      // Téléchargé à la première frappe seulement : la page n'en porte pas le coût.
      const { fetchSuggestions } = await import("../lib/suggest-client")
      const result = await fetchSuggestions(typed)
      if (current !== request.current) return // une frappe plus récente a pris le relais
      if (result.kind === "unavailable") {
        available.current = false
        close()
      } else if (result.kind === "busy") {
        setItems([])
        setOpen(false)
        setMessage(labels.busy)
      } else {
        setItems(result.suggestions)
        setOpen(result.suggestions.length > 0)
        setAnnounce(
          result.suggestions.length === 0
            ? labels.announceNone
            : plural(locale, result.suggestions.length, labels.announceOne, labels.announceOther),
        )
      }
    }, DEBOUNCE_MS)
  }

  function go(item: Suggestion) {
    close()
    navigate(`/produits/${item.productId}`)
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      if (items.length === 0) return
      event.preventDefault()
      if (!open) {
        setOpen(true)
        setActive(event.key === "ArrowDown" ? 0 : items.length - 1)
        return
      }
      const step = event.key === "ArrowDown" ? 1 : -1
      setActive((a) => (a < 0 && step < 0 ? items.length - 1 : (a + step + items.length) % items.length))
    } else if (event.key === "Enter" && open && active >= 0 && items[active]) {
      event.preventDefault()
      go(items[active])
    } else if (event.key === "Escape") {
      if (open) {
        event.preventDefault()
        close()
      } else if (text) {
        event.preventDefault()
        setText("")
      }
    } else if (event.key === "Tab") {
      close()
    }
  }

  return (
    <form action="/produits" role="search" className="relative w-28 sm:w-56" onSubmit={() => close()}>
      <label htmlFor={`${id}-input`} className="sr-only">
        {labels.search}
      </label>
      <input
        id={`${id}-input`}
        name="q"
        type="search"
        role="combobox"
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={listId}
        aria-activedescendant={open && active >= 0 ? `${id}-option-${active}` : undefined}
        autoComplete="off"
        maxLength={100}
        placeholder={labels.search}
        value={text}
        onChange={(event) => onInput(event.target.value)}
        onKeyDown={onKeyDown}
        onBlur={() => setTimeout(close, 120)}
        className="h-10 w-full rounded-full border border-input bg-card px-3 sm:px-4 text-base outline-none focus-visible:border-[var(--shop-color)] focus-visible:ring-2 focus-visible:ring-[var(--shop-color)]/30 md:text-sm"
      />
      <ul
        id={listId}
        role="listbox"
        aria-label={labels.suggestions}
        hidden={!open}
        className="absolute inset-x-0 top-12 z-30 max-h-72 min-w-56 overflow-y-auto rounded-2xl border border-border bg-card p-1 shadow-lg sm:left-auto sm:w-72"
      >
        {open &&
          items.map((item, index) => {
            const length = matchLength(item.name, text)
            return (
              <li
                key={item.productId}
                id={`${id}-option-${index}`}
                role="option"
                aria-selected={index === active}
                onMouseDown={(event) => event.preventDefault()}
                onClick={() => go(item)}
                onMouseEnter={() => setActive(index)}
                className="cursor-pointer rounded-xl px-3 py-2 text-sm aria-selected:bg-muted"
              >
                <strong className="font-semibold">{item.name.slice(0, length)}</strong>
                {item.name.slice(length)}
              </li>
            )
          })}
      </ul>
      <p role="status" aria-live="polite" className="sr-only">
        {message || announce}
      </p>
    </form>
  )
}
