import { useEffect, useState } from "react"

/** Le « # » courant de l'adresse, mis à jour à chaque navigation. */
export function useHash() {
  const [hash, setHash] = useState(() => window.location.hash || "#/")
  useEffect(() => {
    const on = () => setHash(window.location.hash || "#/")
    window.addEventListener("hashchange", on)
    return () => window.removeEventListener("hashchange", on)
  }, [])
  return hash
}

/**
 * Le lien mène-t-il à la page affichée ? Même chemin, et mêmes filtres que ceux du lien.
 * Un lien sans filtre de tri n'est pas actif quand la liste est triée (« Tous » contre « Promotions »).
 * `prefix` : actif aussi sur les sous-pages (un article de l'aide, par exemple).
 */
export function isCurrent(hash: string, href: string, prefix = false) {
  const [path, query = ""] = decodeURIComponent(hash).split("?")
  const [hrefPath, hrefQuery = ""] = decodeURIComponent(href).split("?")
  if (prefix ? !(path === hrefPath || path!.startsWith(`${hrefPath}/`)) : path !== hrefPath) return false
  const params = new URLSearchParams(query)
  const wanted = new URLSearchParams(hrefQuery)
  if (!hrefQuery) return !params.has("tri")
  return [...wanted].every(([k, v]) => params.get(k) === v)
}

/** Soulignement du lien de la page active (aria-current="page"). */
export const currentUnderline = "aria-[current=page]:underline aria-[current=page]:decoration-[1.5px] aria-[current=page]:underline-offset-[10px]"
