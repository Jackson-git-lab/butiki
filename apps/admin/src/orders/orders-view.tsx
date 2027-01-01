import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useQuery } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { getOrder, OrdersError, type OrderDetail, type OrderSummary } from "./orders-api"

export function OrdersFailure({ error }: { error: unknown }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.search.errors" })
  const status = error instanceof OrdersError ? error.status : 0
  const key = status === 400 ? "invalid" : status === 403 ? "forbidden" : status === 404 ? "notFound" : "generic"
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{t(key)}</AlertDescription>
    </Alert>
  )
}

/** Commandes trouvées, puis le détail de celle qu'on ouvre. Lecture seule. */
export function OrderResults({ items }: { items: OrderSummary[] }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.search" })
  const [selected, setSelected] = useState<{ shopId: string; id: string } | null>(null)

  if (items.length === 0) return <p role="status">{t("empty")}</p>
  return (
    <>
      <div className="min-w-0 overflow-x-auto">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t("columns.order")}</TableHead>
              <TableHead>{t("columns.shop")}</TableHead>
              <TableHead>{t("columns.status")}</TableHead>
              <TableHead>{t("columns.total")}</TableHead>
              <TableHead>{t("columns.customer")}</TableHead>
              <TableHead>
                <span className="sr-only">{t("columns.actions")}</span>
              </TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {items.map((order) => (
              <TableRow key={order.id}>
                <TableCell>
                  <span className="font-medium">{order.number}</span>
                  <span className="block text-sm text-muted-foreground">
                    {new Date(order.createdAt).toLocaleString(i18n.language)}
                  </span>
                </TableCell>
                <TableCell className="max-w-48 break-words whitespace-normal">{order.shopName ?? "-"}</TableCell>
                <TableCell>{t(`status.${order.status}`)}</TableCell>
                <TableCell>{formatMoney(order.totalAmount, order.currency)}</TableCell>
                <TableCell className="max-w-48 break-words whitespace-normal">
                  {order.customerName}
                  <span className="block text-sm text-muted-foreground">{order.maskedPhone ?? t("erased")}</span>
                </TableCell>
                <TableCell>
                  <Button
                    variant="outline"
                    className="min-h-11 min-w-11"
                    aria-pressed={selected?.id === order.id}
                    aria-label={t("openOrder", { number: order.number })}
                    onClick={() => setSelected({ shopId: order.shopId, id: order.id })}
                  >
                    {t("open")}
                  </Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
      {selected && (
        <OrderRecord key={selected.id} shopId={selected.shopId} id={selected.id} onClose={() => setSelected(null)} />
      )}
    </>
  )
}

function OrderRecord({ shopId, id, onClose }: { shopId: string; id: string; onClose: () => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.search" })
  // Chaque lecture est journalisée : pas de relecture automatique.
  const detail = useQuery({
    queryKey: ["admin", "order", shopId, id],
    queryFn: () => getOrder(shopId, id),
    staleTime: Infinity,
  })

  if (detail.isError) return <OrdersFailure error={detail.error} />
  if (!detail.data) return <p role="status">{t("loading")}</p>
  return (
    <section aria-labelledby="order-detail" className="flex min-w-0 flex-col gap-4 break-words rounded-xl border p-4">
      <div className="flex min-w-0 flex-wrap items-center justify-between gap-3">
        <h2 id="order-detail" className="min-w-0 text-xl font-semibold">
          {t("detail.title", { number: detail.data.summary.number })}
        </h2>
        <Button variant="outline" className="min-h-11" onClick={onClose}>
          {t("detail.close")}
        </Button>
      </div>
      <OrderBody order={detail.data} />
    </section>
  )
}

function OrderBody({ order }: { order: OrderDetail }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.search" })
  const { summary } = order
  const money = (amount: number) => formatMoney(amount, summary.currency)
  const facts: [string, string][] = [
    [t("columns.shop"), summary.shopName ?? "-"],
    [t("columns.status"), t(`status.${summary.status}`)],
    [t("detail.payment"), t(`payment.${summary.paymentMethod}`)],
    [t("detail.delivery"), order.deliveryMethod ? t(`delivery.${order.deliveryMethod}`) : "-"],
    ...(order.deliveryArea ? ([[t("detail.area"), order.deliveryArea]] as [string, string][]) : []),
    [t("detail.customer"), summary.customerName ?? "-"],
    [t("detail.phone"), summary.maskedPhone ?? t("erased")],
    [t("detail.subtotal"), money(order.subtotalAmount)],
    [t("detail.deliveryFee"), money(order.deliveryAmount)],
    [t("detail.discount"), money(order.discountAmount)],
    [t("columns.total"), money(summary.totalAmount)],
  ]
  return (
    <>
      <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-1 text-sm">
        {facts.map(([label, value]) => (
          <div key={label} className="contents">
            <dt className="text-muted-foreground">{label}</dt>
            <dd className="min-w-0">{value}</dd>
          </div>
        ))}
      </dl>
      <h3 className="font-semibold">{t("detail.lines")}</h3>
      <ul className="flex flex-col gap-1 text-sm">
        {order.lines.map((line, index) => (
          <li key={index}>
            {line.quantity} × {line.productName}
            {line.variantLabel ? ` (${line.variantLabel})` : ""} · {money(line.unitPriceAmount)}
          </li>
        ))}
      </ul>
      <h3 className="font-semibold">{t("detail.history")}</h3>
      <ul className="flex flex-col gap-1 text-sm">
        {order.history.map((change, index) => (
          <li key={index}>
            {new Date(change.changedAt).toLocaleString(i18n.language)} · {t(`status.${change.to}`)} ·{" "}
            {t(`actor.${change.actor}`)}
          </li>
        ))}
      </ul>
    </>
  )
}
