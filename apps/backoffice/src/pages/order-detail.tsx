import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@butiki/ui/components/ui/dialog"
import { Separator } from "@butiki/ui/components/ui/separator"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { toast } from "@butiki/ui/components/ui/sonner"
import { formatMoney } from "@butiki/ui/lib/utils"
import {
  ArrowLeft01Icon,
  Alert02Icon,
  Call02Icon,
  Copy01Icon,
  Location01Icon,
  PrinterIcon,
  WhatsappIcon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useCallback, useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useParams } from "react-router"
import { AuthError } from "../auth/auth-api"
import { BlockPhone } from "../customers/block-phone"
import { failureKey, formatDate, isStale, type ErrorKey } from "../orders/order-errors"
import { StatusBadge } from "../orders/order-ui"
import { RefundCard } from "../orders/refund-card"
import {
  changeStatus,
  getOrder,
  isAction,
  NEEDS_CONFIRMATION,
  whatsappUrl,
  type OrderDetail,
  type ActionStatus,
} from "../orders/orders-api"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

/** Numéro mis à la place de celui d'un client effacé : il ne désigne personne. */
const ERASED_PHONE = "+99900000000"

/** Résultat d'une lecture, rangé sous sa clé : tant que la clé courante diffère, on est en chargement. */
type Loaded = { key: string } & (
  { kind: "error"; message: ErrorKey } | { kind: "not-found" } | { kind: "ready"; order: OrderDetail }
)

/** Détail d'une commande : articles, client, livraison, historique et changement de statut. */
export function OrderDetailPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <Link
        to="/commandes"
        className="inline-flex min-h-11 items-center gap-1 self-start text-sm text-muted-foreground hover:text-foreground"
      >
        <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" />
        {t("detail.back")}
      </Link>
      {shop.kind === "loading" && <Skeleton className="h-40 w-full rounded-xl" aria-busy="true" />}
      {shop.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("errors.generic")}
        </p>
      )}
      {shop.kind === "no-shop" && (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      )}
      {shop.kind === "ready" && <OrderView shopId={shop.shop.id!} shopName={shop.shop.name ?? ""} />}
    </div>
  )
}

function OrderView({ shopId, shopName }: { shopId: string; shopName: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const { orderId = "" } = useParams()
  const [result, setResult] = useState<Loaded>()
  const [notice, setNotice] = useState<string>()
  const [attempt, setAttempt] = useState(0)
  const [busy, setBusy] = useState(false)
  const [confirm, setConfirm] = useState<ActionStatus>()

  const key = `${shopId}|${orderId}|${attempt}`
  const state = result?.key === key ? result : undefined

  const load = useCallback(
    () =>
      getOrder(shopId, orderId)
        .then((order) => setResult({ key, kind: "ready", order }))
        .catch((error) => {
          const notFound =
            error instanceof AuthError && error.failure.kind === "problem" && error.failure.code === "order.not-found"
          setResult(notFound ? { key, kind: "not-found" } : { key, kind: "error", message: failureKey(error) })
        }),
    [shopId, orderId, key],
  )

  useEffect(() => {
    void load()
  }, [load])

  if (!state) return <Skeleton className="h-60 w-full rounded-xl" aria-busy="true" />
  if (state.kind === "not-found") return <p role="alert">{t("detail.notFound")}</p>
  if (state.kind === "error")
    return (
      <div role="alert" className="flex flex-col items-start gap-2">
        <p className="text-danger">{t(state.message)}</p>
        <Button variant="outline" onClick={() => setAttempt((n) => n + 1)}>
          {t("retry")}
        </Button>
      </div>
    )

  const { order } = state
  const money = (amount: number) => formatMoney(amount, order.currency)
  const name = order.customer.name || t("detail.noName")
  const itemCount = order.lines.reduce((sum, l) => sum + l.quantity, 0)

  const apply = async (status: ActionStatus) => {
    setBusy(true)
    setNotice(undefined)
    try {
      const updated = await changeStatus(shopId, order.id, status)
      setResult({ key, kind: "ready", order: updated })
      toast.success(t(`done.${status}`))
    } catch (error) {
      setNotice(t(failureKey(error, "errors.change")))
      // Statut changé entre-temps : on relit la commande pour afficher les actions encore permises.
      if (isStale(error)) await load()
    } finally {
      setBusy(false)
      setConfirm(undefined)
    }
  }

  const copyPhone = async () => {
    try {
      await navigator.clipboard.writeText(order.customer.phone)
      toast.success(t("detail.phoneCopied"))
    } catch {
      toast.error(t("detail.copyFailed"), { description: t("detail.copyFailedHint", { phone: order.customer.phone }) })
    }
  }

  const next = order.nextStatuses.filter(isAction)
  const direct = next.filter((s) => !NEEDS_CONFIRMATION.includes(s))
  const risky = next.filter((s) => NEEDS_CONFIRMATION.includes(s))
  const delivery = order.delivery

  return (
    <>
      <header className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-col gap-1.5">
          <h1 className="text-3xl font-semibold tracking-tight tabular">{t("order", { number: order.number })}</h1>
          <span className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
            <StatusBadge status={order.status} />
            {t(`method.${order.paymentMethod}`)} · {formatDate(order.createdAt, i18n.language)}
          </span>
        </div>
        <Button asChild variant="outline">
          <Link to={`/commandes/${order.id}/bon`}>
            <HugeiconsIcon icon={PrinterIcon} strokeWidth={2} />
            {t("detail.slip")}
          </Link>
        </Button>
      </header>

      {notice && (
        <Alert variant="warning" role="alert">
          <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} />
          <AlertDescription>{notice}</AlertDescription>
        </Alert>
      )}

      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="flex min-w-0 flex-col gap-5">
          <Card>
            <CardHeader>
              <CardTitle className="flex flex-wrap items-center gap-2">
                {t("detail.lines")}
                <span className="text-sm font-normal text-muted-foreground tabular">
                  {t("items", { count: itemCount })}
                </span>
              </CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col">
              {order.lines.map((l) => (
                <div
                  key={`${l.productId}-${l.variantId ?? ""}`}
                  className="flex items-center gap-3 border-b border-border/70 py-3 first:pt-0 last:border-0"
                >
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm leading-6 font-medium">{l.name}</p>
                    {l.variantLabel && <p className="truncate text-xs text-muted-foreground">{l.variantLabel}</p>}
                    <p className="text-xs text-muted-foreground tabular">
                      {t("detail.unitTimes", { price: money(l.unitPriceAmount), quantity: l.quantity })}
                    </p>
                  </div>
                  <span className="shrink-0 text-sm font-medium tabular">{money(l.totalAmount)}</span>
                </div>
              ))}
              {(direct.length > 0 || risky.length > 0) && (
                <div className="flex flex-wrap justify-end gap-2 pt-4" role="group" aria-label={t("detail.nextTitle")}>
                  {risky.map((status) => (
                    <Button key={status} variant="outline" disabled={busy} onClick={() => setConfirm(status)}>
                      {t(`actions.${status}`)}
                    </Button>
                  ))}
                  {direct.map((status) => (
                    <Button key={status} disabled={busy} onClick={() => void apply(status)}>
                      {t(`actions.${status}`)}
                    </Button>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("detail.payment")}</CardTitle>
            </CardHeader>
            <CardContent>
              <dl className="grid grid-cols-[1fr_auto] gap-y-2 text-sm">
                <dt className="text-muted-foreground">{t("detail.subtotal")}</dt>
                <dd className="text-right tabular">{money(order.subtotalAmount)}</dd>
                {order.discountAmount > 0 && (
                  <>
                    <dt className="text-muted-foreground">
                      {order.promoCode ? t("detail.discountWithCode", { code: order.promoCode }) : t("detail.discount")}
                    </dt>
                    <dd className="text-right tabular">{`−\u00a0${money(order.discountAmount)}`}</dd>
                  </>
                )}
                <dt className="text-muted-foreground">{t("detail.delivery")}</dt>
                <dd className="text-right tabular">
                  {order.deliveryAmount ? money(order.deliveryAmount) : t("detail.deliveryFree")}
                </dd>
                <dt className="font-semibold">{t("detail.total")}</dt>
                <dd className="text-right font-semibold tabular">{money(order.totalAmount)}</dd>
              </dl>
            </CardContent>
          </Card>

          <RefundCard
            key={order.id}
            shopId={shopId}
            order={order}
            onChange={(updated) => setResult({ key, kind: "ready", order: updated })}
            onStale={() => void load()}
          />

          <Card>
            <CardHeader>
              <CardTitle>{t("detail.history")}</CardTitle>
            </CardHeader>
            <CardContent>
              <ol className="flex flex-col gap-3">
                {order.history.map((change, i) => (
                  <li key={i} className="flex flex-col gap-0.5 text-sm">
                    <span className="font-medium">
                      {change.from
                        ? t("detail.historyStep", { from: t(`status.${change.from}`), to: t(`status.${change.to}`) })
                        : t("detail.historyFirst", { to: t(`status.${change.to}`) })}
                    </span>
                    <span className="text-xs text-muted-foreground">
                      {t(`actor.${change.actor}`)} · {formatDate(change.changedAt, i18n.language)}
                      {change.reason
                        ? ` · ${
                            change.reason === "TRANSFER_FROM_STORE" || change.reason === "DECLARED_BY_MERCHANT"
                              ? t(`refund.mode.${change.reason}`)
                              : t("detail.reason", { reason: change.reason })
                          }`
                        : ""}
                    </span>
                  </li>
                ))}
              </ol>
            </CardContent>
          </Card>
        </div>

        <div className="flex flex-col gap-5">
          <Card>
            <CardHeader>
              <CardTitle>{t("detail.customer")}</CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col gap-3 text-sm">
              <p className="font-medium">{name}</p>
              <div className="flex items-center gap-2">
                <HugeiconsIcon icon={Call02Icon} strokeWidth={1.9} className="size-4 text-muted-foreground" />
                <span className="tabular">{order.customer.phone}</span>
                <Button
                  variant="ghost"
                  size="icon"
                  aria-label={t("detail.copyPhone")}
                  className="ml-auto size-9"
                  onClick={() => void copyPhone()}
                >
                  <HugeiconsIcon icon={Copy01Icon} strokeWidth={2} />
                </Button>
              </div>
              <Button asChild variant="outline" className="w-full">
                <a
                  href={whatsappUrl(
                    order.customer.phone,
                    t("detail.whatsappText", { shop: shopName, number: order.number }),
                  )}
                  target="_blank"
                  rel="noopener noreferrer"
                  aria-label={t("detail.whatsapp", { name })}
                >
                  <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                  {t("detail.whatsappShort")}
                </a>
              </Button>
              {order.customer.phone !== ERASED_PHONE && (
                <BlockPhone
                  key={order.id}
                  shopId={shopId}
                  phone={order.customer.phone}
                  blockedId={order.blockedPhoneId}
                  onChange={(blockedPhoneId) => setResult({ key, kind: "ready", order: { ...order, blockedPhoneId } })}
                />
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("detail.deliveryTitle")}</CardTitle>
            </CardHeader>
            <CardContent className="flex gap-2 text-sm">
              <HugeiconsIcon
                icon={Location01Icon}
                strokeWidth={1.9}
                className="mt-0.5 size-4 shrink-0 text-muted-foreground"
              />
              <div className="flex flex-col gap-0.5">
                <p className="font-medium">{delivery.method === "PICKUP" ? t("detail.pickup") : t("detail.home")}</p>
                {delivery.pickupName && <p>{delivery.pickupName}</p>}
                {delivery.pickupAddress && <p className="text-muted-foreground">{delivery.pickupAddress}</p>}
                {delivery.area && (
                  <p>
                    {delivery.area}
                    {delivery.district ? `, ${delivery.district}` : ""}
                  </p>
                )}
                {delivery.landmark && (
                  <p className="text-muted-foreground">{t("detail.landmark", { landmark: delivery.landmark })}</p>
                )}
                {delivery.zoneName && (
                  <p className="text-muted-foreground">{t("detail.zone", { zone: delivery.zoneName })}</p>
                )}
                {delivery.delay && (
                  <p className="text-muted-foreground">{t("detail.delay", { delay: delivery.delay })}</p>
                )}
              </div>
            </CardContent>
          </Card>
        </div>
      </div>

      <Dialog open={confirm !== undefined} onOpenChange={(open) => !open && setConfirm(undefined)}>
        <DialogContent className="sm:max-w-md">
          {confirm && (
            <>
              <DialogHeader>
                <DialogTitle>{t(`confirm.${confirm as "CANCELLED"}.title`, { number: order.number })}</DialogTitle>
                <DialogDescription>{t(`confirm.${confirm as "CANCELLED"}.description`)}</DialogDescription>
              </DialogHeader>
              <Separator />
              <DialogFooter>
                <DialogClose asChild>
                  <Button variant="outline">{t(`confirm.${confirm as "CANCELLED"}.keep`)}</Button>
                </DialogClose>
                <Button variant="destructive" disabled={busy} onClick={() => void apply(confirm)}>
                  {t(`confirm.${confirm as "CANCELLED"}.action`)}
                </Button>
              </DialogFooter>
            </>
          )}
        </DialogContent>
      </Dialog>
    </>
  )
}
