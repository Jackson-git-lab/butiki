import type { Entry } from "./journal-api"

/** Ce qu'un service a déjà envoyé, du plus récent au plus ancien, et s'il lui en reste. */
export type Loaded = { items: Entry[]; hasMore: boolean }

const time = (entry: Entry) => Date.parse(entry.at)

/**
 * Réunit les journaux par date. Un service qui a d'autres lignes pourrait en avoir de plus récentes que les plus
 * anciennes des autres : on s'arrête à la plus ancienne ligne reçue de ce service, et on lui demande la suite.
 *
 * @returns les lignes dont l'ordre est sûr, et les services à relancer pour aller plus loin
 */
export function merge<K extends string>(loaded: Partial<Record<K, Loaded>>) {
  const sources = Object.entries(loaded) as [K, Loaded][]
  const floors = sources
    .filter(([, source]) => source.hasMore && source.items.length > 0)
    .map(([name, source]) => [name, time(source.items[source.items.length - 1]!)] as const)
  const horizon = Math.max(-Infinity, ...floors.map(([, floor]) => floor))
  const items = sources
    .flatMap(([, source]) => source.items)
    .filter((entry) => time(entry) >= horizon)
    .sort((a, b) => time(b) - time(a) || b.id.localeCompare(a.id))
  return { items, next: floors.filter(([, floor]) => floor === horizon).map(([name]) => name) }
}
