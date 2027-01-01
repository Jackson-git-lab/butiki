import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Empty, EmptyDescription, EmptyHeader, EmptyTitle } from "@butiki/ui/components/ui/empty"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { Textarea } from "@butiki/ui/components/ui/textarea"
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { useStepUp } from "../auth/use-step-up"
import { searchOrders } from "../orders/orders-api"
import { OrderResults, OrdersFailure } from "../orders/orders-view"
import {
  getShop,
  listShops,
  moderateShop,
  ShopsError,
  type Moderation,
  type ModerationAction,
  type Publication,
  type ShopDetail,
  type ShopSummary,
} from "./shops-api"

const PAGE_SIZE = 20
const MODERATIONS: Moderation[] = ["ACTIVE", "SUSPENDED", "BANNED"]
const PUBLICATIONS: Publication[] = ["DRAFT", "PUBLISHED", "SUSPENDED", "CLOSED"]
const MODERATION_VARIANT = { ACTIVE: "neutral", SUSPENDED: "warning", BANNED: "danger" } as const
const ACTIONS_FROM: Record<Moderation, ModerationAction[]> = {
  ACTIVE: ["SUSPEND", "BAN"],
  SUSPENDED: ["BAN", "REACTIVATE"],
  BANNED: ["REACTIVATE"],
}
const CONTROL =
  "min-h-11 min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

/** Message pour un refus de l'API : le code, jamais le texte du serveur. */
function useFailure() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.shops.errors" })
  return (error: unknown) => {
    if (!(error instanceof ShopsError)) return t("generic")
    if (error.code === "auth.reauthentication-required") return t("reauthenticate")
    if (error.status === 403) return t("forbidden")
    if (error.status === 404) return t("notFound")
    if (error.code === "shop.moderation-not-allowed") return t("notAllowed")
    if (error.code === "shop.moderation-reason-invalid") return t("invalidReason")
    return t("generic")
  }
}

/** Boutiques de la plateforme : liste filtrable et paginée, fiche avec historique, décision de modération. */
export function ShopsPage({ heading: Heading = "h1" }: { heading?: "h1" | "h2" }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.shops" })
  const failure = useFailure()
  const [search, setSearch] = useState("")
  const [q, setQ] = useState("")
  const [moderation, setModeration] = useState<Moderation | "">("")
  const [status, setStatus] = useState<Publication | "">("")
  const [offset, setOffset] = useState(0)
  const [selected, setSelected] = useState<string | null>(null)
  const shops = useQuery({
    queryKey: ["admin", "shops", q, moderation, status, offset],
    queryFn: () =>
      listShops({
        q: q || undefined,
        moderationStatus: moderation || undefined,
        status: status || undefined,
        limit: PAGE_SIZE,
        offset,
      }),
  })

  const filter = <T extends string>(set: (value: T | "") => void) => {
    return (e: { target: { value: string } }) => {
      set(e.target.value as T | "")
      setOffset(0)
    }
  }

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <Heading className="text-3xl font-semibold tracking-tight">{t("title")}</Heading>
      <form
        className="flex min-w-0 flex-wrap items-end gap-4"
        onSubmit={(e) => {
          e.preventDefault()
          setQ(search.trim())
          setOffset(0)
        }}
      >
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("search.label")}
          <input
            type="search"
            className={CONTROL}
            value={search}
            maxLength={60}
            onChange={(e) => setSearch(e.target.value)}
          />
        </label>
        <Button type="submit" variant="outline" className="min-h-11">
          {t("search.submit")}
        </Button>
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("filters.moderation")}
          <select className={CONTROL} value={moderation} onChange={filter<Moderation>(setModeration)}>
            <option value="">{t("filters.all")}</option>
            {MODERATIONS.map((m) => (
              <option key={m} value={m}>
                {t(`moderation.${m}`)}
              </option>
            ))}
          </select>
        </label>
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("filters.status")}
          <select className={CONTROL} value={status} onChange={filter<Publication>(setStatus)}>
            <option value="">{t("filters.all")}</option>
            {PUBLICATIONS.map((p) => (
              <option key={p} value={p}>
                {t(`publication.${p}`)}
              </option>
            ))}
          </select>
        </label>
      </form>
      {shops.isError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{failure(shops.error)}</AlertDescription>
        </Alert>
      )}
      {shops.isPending && <p role="status">{t("loading")}</p>}
      {shops.isSuccess && shops.data.items.length === 0 && (
        <Empty className="border">
          <EmptyHeader>
            <EmptyTitle>{t("emptyTitle")}</EmptyTitle>
            <EmptyDescription>{t("emptyDescription")}</EmptyDescription>
          </EmptyHeader>
        </Empty>
      )}
      {shops.isSuccess && shops.data.items.length > 0 && (
        <>
          <div className="min-w-0 overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t("columns.name")}</TableHead>
                  <TableHead>{t("columns.country")}</TableHead>
                  <TableHead>{t("columns.status")}</TableHead>
                  <TableHead>{t("columns.moderation")}</TableHead>
                  <TableHead>{t("columns.created")}</TableHead>
                  <TableHead>
                    <span className="sr-only">{t("columns.actions")}</span>
                  </TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {shops.data.items.map((shop) => (
                  <ShopRow key={shop.id} shop={shop} selected={selected === shop.id} onSelect={setSelected} />
                ))}
              </TableBody>
            </Table>
          </div>
          <nav aria-label={t("pagination.label")} className="flex flex-wrap items-center gap-3">
            <Button
              variant="outline"
              className="min-h-11"
              disabled={offset === 0}
              onClick={() => setOffset(Math.max(0, offset - PAGE_SIZE))}
            >
              {t("pagination.previous")}
            </Button>
            <span className="text-sm" role="status">
              {t("pagination.range", {
                from: offset + 1,
                to: offset + shops.data.items.length,
                total: shops.data.total.toLocaleString(i18n.language),
              })}
            </span>
            <Button
              variant="outline"
              className="min-h-11"
              disabled={offset + shops.data.items.length >= shops.data.total}
              onClick={() => setOffset(offset + PAGE_SIZE)}
            >
              {t("pagination.next")}
            </Button>
          </nav>
        </>
      )}
      {selected && <ShopRecord id={selected} onClose={() => setSelected(null)} />}
    </div>
  )
}

function ShopRow({
  shop,
  selected,
  onSelect,
}: {
  shop: ShopSummary
  selected: boolean
  onSelect: (id: string) => void
}) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.shops" })
  return (
    <TableRow data-state={selected ? "selected" : undefined}>
      <TableCell className="max-w-56 break-words whitespace-normal">
        <span className="font-medium">{shop.name}</span>
        <br />
        <span className="text-sm text-muted-foreground">{shop.slug}</span>
      </TableCell>
      <TableCell>{shop.country}</TableCell>
      <TableCell>
        {t(`publication.${shop.status}`)}
        {shop.paused && <span className="block text-xs text-muted-foreground">{t("paused")}</span>}
      </TableCell>
      <TableCell>
        <Badge variant={MODERATION_VARIANT[shop.moderation]}>{t(`moderation.${shop.moderation}`)}</Badge>
      </TableCell>
      <TableCell>{new Date(shop.createdAt).toLocaleDateString(i18n.language)}</TableCell>
      <TableCell>
        <Button
          variant="outline"
          className="min-h-11 min-w-11"
          aria-pressed={selected}
          aria-label={`${t("open")} ${shop.name}`}
          onClick={() => onSelect(shop.id)}
        >
          {t("open")}
        </Button>
      </TableCell>
    </TableRow>
  )
}

function ShopRecord({ id, onClose }: { id: string; onClose: () => void }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.shops" })
  const failure = useFailure()
  const client = useQueryClient()
  const stepUp = useStepUp()
  const isAdmin = useIsAdmin()
  const detail = useQuery({ queryKey: ["admin", "shop", id], queryFn: () => getShop(id) })
  const [choice, setChoice] = useState<ModerationAction | null>(null)
  const [reason, setReason] = useState("")
  const [confirming, setConfirming] = useState(false)

  const deciding = useMutation({
    mutationFn: (action: ModerationAction) => stepUp(() => moderateShop(id, action, reason.trim())),
    onSuccess: (data: ShopDetail) => {
      client.setQueryData(["admin", "shop", id], data)
      void client.invalidateQueries({ queryKey: ["admin", "shops"] })
      setReason("")
      setChoice(null)
      setConfirming(false)
    },
    onError: () => setConfirming(false),
  })

  if (detail.isError) {
    return (
      <Alert variant="destructive" role="alert">
        <AlertDescription>{failure(detail.error)}</AlertDescription>
      </Alert>
    )
  }
  if (!detail.data) return <p role="status">{t("loading")}</p>
  const { summary, history } = detail.data
  const actions = ACTIONS_FROM[summary.moderation]
  const date = (value: string) => new Date(value).toLocaleString(i18n.language)

  return (
    <section aria-labelledby="shop-record" className="flex min-w-0 flex-col gap-4 break-words rounded-xl border p-4">
      <div className="flex min-w-0 flex-wrap items-center justify-between gap-3">
        <h2 id="shop-record" className="min-w-0 text-xl font-semibold">
          {t("detail.title", { name: summary.name })}
        </h2>
        <Button variant="outline" className="min-h-11" onClick={onClose}>
          {t("detail.close")}
        </Button>
      </div>
      <dl className="grid min-w-0 grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
        <dt className="text-muted-foreground">{t("detail.address")}</dt>
        <dd className="min-w-0 break-all">{summary.slug}</dd>
        <dt className="text-muted-foreground">{t("columns.country")}</dt>
        <dd>{summary.country}</dd>
        <dt className="text-muted-foreground">{t("columns.status")}</dt>
        <dd>{t(`publication.${summary.status}`)}</dd>
        <dt className="text-muted-foreground">{t("columns.moderation")}</dt>
        <dd>
          <Badge variant={MODERATION_VARIANT[summary.moderation]}>{t(`moderation.${summary.moderation}`)}</Badge>
        </dd>
        {detail.data.moderationReason && summary.moderation !== "ACTIVE" && (
          <>
            <dt className="text-muted-foreground">{t("detail.reason")}</dt>
            <dd className="min-w-0">{detail.data.moderationReason}</dd>
          </>
        )}
        <dt className="text-muted-foreground">{t("detail.owner")}</dt>
        <dd className="min-w-0 break-all">{detail.data.ownerAccountId}</dd>
        <dt className="text-muted-foreground">{t("detail.published")}</dt>
        <dd>{detail.data.publishedAt ? date(detail.data.publishedAt) : t("detail.none")}</dd>
      </dl>

      {detail.data.contacts && (
        <>
          <h3 className="font-semibold">{t("detail.contacts")}</h3>
          <address className="text-sm break-words not-italic">
            {detail.data.contacts.sellerName}
            <br />
            {detail.data.contacts.address}
            <br />
            {detail.data.contacts.phone}
            <br />
            {detail.data.contacts.email}
          </address>
        </>
      )}

      <RecentOrders key={id} shopId={id} />

      <h3 className="font-semibold">{t("detail.history")}</h3>
      {history.length === 0 ? (
        <p className="text-sm">{t("detail.noHistory")}</p>
      ) : (
        <ul className="flex flex-col gap-2 text-sm">
          {history.map((entry) => (
            <li key={entry.id} className="min-w-0 rounded-lg bg-secondary p-3">
              <strong>
                {t("detail.entry", {
                  action: t(`action.${entry.action}`),
                  from: t(`moderation.${entry.previousStatus}`),
                  to: t(`moderation.${entry.newStatus}`),
                })}
              </strong>
              <br />
              {date(entry.createdAt)} · {t("detail.by", { id: entry.actorAccountId })}
              <br />
              {entry.reason}
            </li>
          ))}
        </ul>
      )}

      {isAdmin && (
        <form
          className="flex min-w-0 flex-col gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            if (choice) setConfirming(true)
          }}
        >
          <fieldset className="flex flex-wrap gap-4">
            <legend className="text-sm font-medium">{t("decision.legend")}</legend>
            {actions.map((value) => (
              <label key={value} className="flex min-h-11 items-center gap-2">
                <input
                  type="radio"
                  name="moderation-action"
                  className="size-5"
                  checked={choice === value}
                  onChange={() => {
                    setChoice(value)
                    setConfirming(false)
                  }}
                />
                {t(`action.${value}`)}
              </label>
            ))}
          </fieldset>
          <label htmlFor="moderation-reason" className="text-sm font-medium">
            {t("decision.reason")}
          </label>
          <Textarea id="moderation-reason" value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
          <p className="text-xs text-muted-foreground">{t("decision.hint")}</p>
          <p className="text-xs text-muted-foreground">{t("decision.reauthenticate")}</p>
          {!confirming && (
            <Button type="submit" className="min-h-11 self-start" disabled={!choice || reason.trim().length < 3}>
              {t("decision.submit")}
            </Button>
          )}
          {confirming && choice && (
            <Alert variant="warning" role="alert">
              <AlertDescription className="flex flex-col gap-3">
                <span>{t("decision.confirm", { action: t(`action.${choice}`) })}</span>
                <span className="flex flex-wrap gap-3">
                  <Button
                    type="button"
                    className="min-h-11"
                    disabled={deciding.isPending}
                    onClick={() => deciding.mutate(choice)}
                  >
                    {t("decision.confirmYes")}
                  </Button>
                  <Button type="button" variant="outline" className="min-h-11" onClick={() => setConfirming(false)}>
                    {t("decision.confirmNo")}
                  </Button>
                </span>
              </AlertDescription>
            </Alert>
          )}
          {deciding.isError && (
            <Alert variant="destructive" role="alert">
              <AlertDescription>{failure(deciding.error)}</AlertDescription>
            </Alert>
          )}
        </form>
      )}
    </section>
  )
}

/** Les dernières commandes, sur demande : chaque recherche est journalisée. */
function RecentOrders({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.shops.detail" })
  const orders = useMutation({ mutationFn: () => searchOrders({ shopId }) })

  return (
    <div className="flex min-w-0 flex-col gap-3">
      <h3 className="font-semibold">{t("orders")}</h3>
      {!orders.isSuccess && (
        <Button
          variant="outline"
          className="min-h-11 self-start"
          disabled={orders.isPending}
          onClick={() => orders.mutate()}
        >
          {t("showOrders")}
        </Button>
      )}
      {orders.isError && <OrdersFailure error={orders.error} />}
      {orders.isSuccess && <OrderResults items={orders.data} />}
    </div>
  )
}
