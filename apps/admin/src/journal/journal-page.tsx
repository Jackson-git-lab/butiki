import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { useInfiniteQuery } from "@tanstack/react-query"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { SOURCES, type Cursor, type Entry, type Service } from "./journal-api"
import { merge, type Loaded } from "./merge"

function useSource(service: Service, enabled: boolean) {
  return useInfiniteQuery({
    queryKey: ["journal", service],
    queryFn: ({ pageParam }) => SOURCES[service](pageParam),
    initialPageParam: undefined as Cursor,
    getNextPageParam: (page): Cursor => {
      const last = page.items[page.items.length - 1]
      return page.hasMore && last ? { before: last.at, beforeId: last.id } : undefined
    },
    enabled,
  })
}

/** Journal de l'équipe, réservé à l'administrateur : le serveur le refuse aux autres. */
export function JournalPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.journal" })
  const isAdmin = useIsAdmin()
  const queries = {
    commerce: useSource("commerce", isAdmin),
    payments: useSource("payments", isAdmin),
    identity: useSource("identity", isAdmin),
  }
  const services = Object.keys(queries) as Service[]

  const loaded: Partial<Record<Service, Loaded>> = {}
  for (const service of services) {
    const pages = queries[service].data?.pages
    if (pages) {
      loaded[service] = { items: pages.flatMap((p) => p.items), hasMore: queries[service].hasNextPage }
    }
  }
  const { items, next } = merge(loaded)
  const pending = services.some((s) => queries[s].isPending)
  const failed = services.filter((s) => queries[s].isError)
  const fetching = services.some((s) => queries[s].isFetchingNextPage)

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {!isAdmin ? (
        <p className="text-sm">{t("adminOnly")}</p>
      ) : (
        <>
          <p className="max-w-3xl text-sm text-muted-foreground">{t("intro")}</p>
          {failed.map((service) => (
            <Alert key={service} variant="destructive" role="alert">
              <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
                <span>{t(`down.${service}`)}</span>
                <Button variant="outline" className="min-h-11" onClick={() => void queries[service].refetch()}>
                  {t("retry")}
                </Button>
              </AlertDescription>
            </Alert>
          ))}
          {pending && !failed.length && <p role="status">{t("loading")}</p>}
          {!pending && items.length === 0 && <p className="text-sm">{t("empty")}</p>}
          {(!pending || failed.length > 0) && (
            <ul className="flex min-w-0 flex-col gap-2 text-sm">
              {items.map((entry) => (
                <Line key={entry.id} entry={entry} />
              ))}
            </ul>
          )}
          {next.length > 0 && (
            <Button
              variant="outline"
              className="min-h-11 self-start"
              disabled={fetching}
              onClick={() => next.forEach((service) => void queries[service].fetchNextPage())}
            >
              {t("more")}
            </Button>
          )}
        </>
      )}
    </div>
  )
}

function Line({ entry }: { entry: Entry }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.journal" })
  return (
    <li className="min-w-0 rounded-lg bg-secondary p-3 break-words">
      <strong>
        {t(`source.${entry.source}`, { defaultValue: entry.source })}
        {" · "}
        {t(`action.${entry.action}`, { defaultValue: entry.action })}
      </strong>
      <br />
      {new Date(entry.at).toLocaleString(i18n.language)}
      {" · "}
      {entry.actor ? t("by", { id: entry.actor }) : t("system")}
      {entry.shopId && <span className="block break-all">{t("shop", { id: entry.shopId })}</span>}
      {entry.target && <span className="block break-all">{t("target", { id: entry.target })}</span>}
      {entry.reason && <span className="block">{entry.reason}</span>}
    </li>
  )
}
