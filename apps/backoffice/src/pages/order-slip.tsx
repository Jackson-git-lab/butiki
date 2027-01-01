import { Button } from "@butiki/ui/components/ui/button"
import { formatMoney } from "@butiki/ui/lib/utils"
import { ArrowLeft01Icon, PrinterIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useParams } from "react-router"
import { getOrder, type OrderDetail } from "../orders/orders-api"
import { useCurrentShop } from "../products/use-shop"
import { legalInfo } from "../settings/settings-api"

/**
 * Bon de livraison imprimable, pleine page (hors du cadre du back-office). Format A6 à l'impression ;
 * la barre d'outils et les marges d'écran disparaissent grâce aux variantes `print:`.
 */
export function OrderSlipPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const shop = useCurrentShop()
  const { orderId = "" } = useParams()
  const [order, setOrder] = useState<OrderDetail>()
  const [failed, setFailed] = useState(false)
  const [shopPhone, setShopPhone] = useState<string>()
  const shopId = shop.kind === "ready" ? shop.shop.id! : undefined

  useEffect(() => {
    if (!shopId) return
    let active = true
    getOrder(shopId, orderId)
      .then((o) => active && setOrder(o))
      .catch(() => active && setFailed(true))
    legalInfo(shopId)
      .then((legal) => active && setShopPhone(legal?.phone))
      .catch(() => undefined)
    return () => {
      active = false
    }
  }, [shopId, orderId])

  if (shop.kind === "error" || failed)
    return (
      <p role="alert" className="p-10 text-center text-danger">
        {t("errors.generic")}
      </p>
    )
  if (!order || shop.kind !== "ready") return <p className="p-10 text-center text-muted-foreground">{t("loading")}</p>

  const cashOnDelivery = order.paymentMethod === "CASH_ON_DELIVERY" && order.status !== "DELIVERED"
  const delivery = order.delivery

  return (
    <div className="min-h-svh bg-muted/50 print:bg-white">
      <style>{`@media print { @page { size: A6; margin: 6mm } }`}</style>
      <header className="flex flex-wrap items-center gap-3 border-b border-border/70 bg-card px-4 py-3 print:hidden">
        <Button asChild variant="ghost">
          <Link to={`/commandes/${order.id}`}>
            <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
            {t("slipPage.back")}
          </Link>
        </Button>
        <h1 className="flex-1 text-base font-semibold">{t("slipPage.title", { number: order.number })}</h1>
        <Button onClick={() => window.print()}>
          <HugeiconsIcon icon={PrinterIcon} strokeWidth={2} />
          {t("slipPage.print")}
        </Button>
      </header>
      <main>
        <p className="mx-auto max-w-3xl px-4 pt-4 text-sm text-muted-foreground print:hidden">{t("slipPage.hint")}</p>
        <article
          aria-label={t("slipPage.title", { number: order.number })}
          data-testid="delivery-slip"
          className="mx-auto my-6 flex w-[105mm] max-w-full flex-col gap-3 bg-white p-5 text-[#1d1d1f] shadow-pop print:my-0 print:w-full print:p-0 print:shadow-none"
        >
          <div className="flex items-start justify-between gap-3 border-b-2 border-[#1d1d1f] pb-2">
            <div>
              <p className="text-[15px] font-bold">{shop.shop.name}</p>
              {shopPhone && <p className="text-[11px]">{shopPhone}</p>}
            </div>
            <p className="text-right text-[22px] leading-none font-bold tabular">
              {t("order", { number: order.number })}
            </p>
          </div>
          <div className="flex flex-col gap-0.5">
            <p className="text-[10px] font-semibold uppercase">{t("slipPage.deliverTo")}</p>
            <p className="text-[18px] leading-tight font-bold">{order.customer.name || order.customer.phone}</p>
            <p className="text-[16px] font-semibold tabular">{order.customer.phone}</p>
            {delivery.method === "PICKUP" ? (
              <>
                <p className="text-[13px]">{t("slipPage.pickupNote")}</p>
                {delivery.pickupName && <p className="text-[13px] font-semibold">{delivery.pickupName}</p>}
                {delivery.pickupAddress && <p className="text-[12px]">{delivery.pickupAddress}</p>}
              </>
            ) : (
              <>
                <p className="text-[13px]">{[delivery.area, delivery.district].filter(Boolean).join(", ")}</p>
                {delivery.landmark && (
                  <p className="text-[12px]">{t("detail.landmark", { landmark: delivery.landmark })}</p>
                )}
              </>
            )}
          </div>
          <ul className="flex flex-col gap-0.5 border-y border-dashed border-[#1d1d1f]/40 py-2 text-[12px]">
            {order.lines.map((l) => (
              <li key={`${l.productId}-${l.variantId ?? ""}`}>
                {l.quantity} × {l.name}
                {l.variantLabel ? `, ${l.variantLabel}` : ""}
              </li>
            ))}
          </ul>
          {order.discountAmount > 0 && (
            <p className="flex justify-between gap-3 text-[12px]">
              <span>
                {order.promoCode ? t("detail.discountWithCode", { code: order.promoCode }) : t("detail.discount")}
              </span>
              <span className="tabular">{`−\u00a0${formatMoney(order.discountAmount, order.currency)}`}</span>
            </p>
          )}
          <div className="flex flex-col self-start rounded-md border-2 border-[#1d1d1f] px-3 py-2">
            <span className="text-[10px] font-semibold uppercase">
              {cashOnDelivery ? t("slipPage.collect") : t("slipPage.alreadyPaid")}
            </span>
            <span className="text-[22px] leading-tight font-bold tabular">
              {cashOnDelivery ? formatMoney(order.totalAmount, order.currency) : t(`method.${order.paymentMethod}`)}
            </span>
          </div>
          <p className="text-[9px] leading-snug text-[#555]">{t("slipPage.call")}</p>
        </article>
      </main>
    </div>
  )
}
