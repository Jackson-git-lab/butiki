import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import type { OrderDetail } from "./orders-api"
import { RefundDialog } from "./refund-dialog"
import { isShopOwner, orderRefunds, refundedAs, refundModes, type Refund } from "./refunds-api"

type Props = {
  shopId: string
  order: OrderDetail
  onChange: (order: OrderDetail) => void
  onStale: () => void
}

type Tracking = { key: string } & ({ kind: "error" } | { kind: "ready"; refunds: Refund[] })

/** Remboursement d'une commande et son suivi, pour le propriétaire seulement. */
export function RefundCard({ shopId, order, onChange, onStale }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const [owner, setOwner] = useState(false)
  const [result, setResult] = useState<Tracking>()
  const [attempt, setAttempt] = useState(0)
  const [open, setOpen] = useState(false)
  // Paiements apprend la déclaration après coup : son état peut encore dire « bloqué ».
  const [declaredNow, setDeclaredNow] = useState(false)

  useEffect(() => {
    let active = true
    isShopOwner()
      .then((value) => active && setOwner(value))
      .catch(() => {})
    return () => {
      active = false
    }
  }, [])

  // Paiements ne connaît que les paiements en ligne ; une commande annulée peut avoir un paiement tardif rendu.
  const tracked =
    owner && order.paymentMethod !== "CASH_ON_DELIVERY" && ["REFUNDED", "CANCELLED"].includes(order.status)
  const key = `${shopId}|${order.id}|${order.status}|${attempt}`
  const tracking = tracked && result?.key === key ? result : undefined

  useEffect(() => {
    if (!tracked) return
    let active = true
    orderRefunds(shopId, order.id)
      .then((refunds) => active && setResult({ key, kind: "ready", refunds }))
      .catch(() => active && setResult({ key, kind: "error" }))
    return () => {
      active = false
    }
  }, [tracked, shopId, order.id, key])

  if (!owner) return null

  const refunds = tracking?.kind === "ready" ? tracking.refunds : undefined
  const modes = declaredNow ? [] : refundModes(order, refunds)
  const requested = refundedAs(order)
  if (!modes.length && order.status !== "REFUNDED" && !refunds?.length) return null

  const money = (amount: number) => formatMoney(amount, order.currency)

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("refund.cardTitle")}</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-3 text-sm">
        {tracked && !tracking && <Skeleton className="h-5 w-full" aria-busy="true" />}
        {tracking?.kind === "error" && (
          <p role="alert" className="text-danger">
            {t("refund.errors.tracking")}
          </p>
        )}
        {refunds?.map((refund) => (
          <p key={refund.id}>
            <span className="font-medium tabular">{money(refund.amount)}</span>
            {" · "}
            {t(`refund.status.${refund.status}`)}
            {refund.blockedReason && (
              <span className="block text-muted-foreground">{t(`refund.blocked.${refund.blockedReason}`)}</span>
            )}
          </p>
        ))}
        {requested === "TRANSFER_FROM_STORE" && refunds?.length === 0 && <p>{t("refund.pending")}</p>}
        {(declaredNow || (requested === "DECLARED_BY_MERCHANT" && !refunds?.length)) && (
          <p>{t("refund.declaredByYou")}</p>
        )}
        {order.status === "REFUNDED" && order.paymentMethod !== "CASH_ON_DELIVERY" && (
          <p className="text-muted-foreground">{t("refund.feesNotReturned")}</p>
        )}
        <div className="flex flex-wrap gap-2">
          {tracked && (
            <Button variant="ghost" disabled={!tracking} onClick={() => setAttempt((n) => n + 1)}>
              {t("refund.refresh")}
            </Button>
          )}
          {modes.length > 0 && (
            <Button variant="outline" onClick={() => setOpen(true)}>
              {t(order.status === "REFUNDED" ? "refund.declare" : "refund.start")}
            </Button>
          )}
        </div>
      </CardContent>
      {open && modes.length > 0 && (
        <RefundDialog
          shopId={shopId}
          order={order}
          modes={modes}
          onClose={() => setOpen(false)}
          onRefunded={(updated, mode) => {
            setOpen(false)
            setDeclaredNow(mode === "DECLARED_BY_MERCHANT")
            onChange(updated)
          }}
          onStale={() => {
            setOpen(false)
            onStale()
          }}
        />
      )}
    </Card>
  )
}
