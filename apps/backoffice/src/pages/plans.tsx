import { unlimitedProducts } from "@butiki/ui/lib/plans"
import { PageHeader } from "@butiki/ui/components/commerce"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useCallback, useEffect, useState, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { isShopOwner } from "../orders/refunds-api"
import { useCurrentShop } from "../products/use-shop"
import type { Shop } from "../settings/settings-api"
import { checkoutErrorKey, type CheckoutErrorKey } from "../subscription/checkout-errors"
import { formatDay } from "../subscription/dates"
import { Invoices } from "../subscription/invoices"
import { PaymentProgress } from "../subscription/payment-progress"
import { checkout, getSubscription, type Subscription } from "../subscription/subscription-api"
import { SHOP_WIZARD } from "./sign-up"

type Status = Subscription["status"]
const BADGES: Record<Status, "info" | "success" | "warning" | "neutral"> = {
  TRIALING: "info",
  TRIAL_ENDED: "warning",
  ACTIVE: "success",
  PAST_DUE: "warning",
  PAUSED: "warning",
  CLOSED: "neutral",
}

/** Offre et facturation : l'abonnement de la boutique, son prix avec les frais, et le paiement par Wave. */
export function PlansPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.plans" })
  const shop = useCurrentShop()
  return (
    <div className="flex flex-col gap-5">
      {shop.kind === "loading" && (
        <div role="status" aria-busy="true" aria-label={t("loading")} className="flex flex-col gap-4">
          <Skeleton className="h-10 w-72" />
          <Skeleton className="h-64 rounded-xl" />
        </div>
      )}
      {shop.kind === "error" && <LoadError onRetry={() => window.location.reload()} />}
      {shop.kind === "no-shop" && (
        <>
          <PageHeader title={t("title")} />
          <p className="text-muted-foreground">{t("noShop")}</p>
          <Button asChild className="self-start">
            <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
          </Button>
        </>
      )}
      {shop.kind === "ready" && <Plans shop={shop.shop} />}
    </div>
  )
}

function LoadError({ onRetry }: { onRetry: () => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.plans" })
  return (
    <Card role="alert" className="items-start gap-3 px-5">
      <CardTitle>{t("unavailable")}</CardTitle>
      <Button variant="outline" onClick={onRetry}>
        {t("retry")}
      </Button>
    </Card>
  )
}

type State = { kind: "loading" } | { kind: "error" } | { kind: "ready"; subscription: Subscription; owner: boolean }

function Plans({ shop }: { shop: Shop }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.plans" })
  const shopId = shop.id!
  const [state, setState] = useState<State>({ kind: "loading" })
  const [attempt, setAttempt] = useState(0)
  const [paying, setPaying] = useState<string>()
  const [failure, setFailure] = useState<CheckoutErrorKey>()
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    const [subscription, owner] = await Promise.all([getSubscription(shopId), isShopOwner()])
    return { kind: "ready", subscription, owner } as const
  }, [shopId])

  useEffect(() => {
    let active = true
    load()
      .catch((): State => ({ kind: "error" }))
      .then((loaded) => active && setState(loaded))
    return () => {
      active = false
    }
  }, [load, attempt])

  if (state.kind === "loading") {
    return <Skeleton role="status" aria-busy="true" aria-label={t("loading")} className="h-64 rounded-xl" />
  }
  if (state.kind === "error") return <LoadError onRetry={() => setAttempt((a) => a + 1)} />

  const { subscription: sub, owner } = state
  const gross = sub.openCharge?.grossAmount ?? sub.pricing?.grossAmount
  const currency = sub.openCharge?.currency ?? sub.pricing?.currency
  // Une échéance ouverte garde son prix : il prime sur le tarif du jour.
  const shown = sub.openCharge
    ? { ...sub.openCharge, amount: sub.openCharge.grossAmount - sub.openCharge.feeAmount }
    : sub.pricing
  // Une période active et déjà payée n'a rien à payer avant son échéance.
  const payable = sub.status !== "CLOSED" && (sub.status !== "ACTIVE" || !!sub.openCharge)
  const day = (iso?: string) => (iso ? formatDay(iso, i18n.language) : "")
  const date =
    sub.status === "TRIALING" || sub.status === "TRIAL_ENDED"
      ? day(sub.trialEndsAt)
      : sub.status === "PAST_DUE"
        ? day(sub.graceEndsAt)
        : day(sub.currentPeriodEnd)

  async function pay() {
    if (gross === undefined) return
    setBusy(true)
    setFailure(undefined)
    try {
      const response = await checkout(shopId, sub.planCode, gross)
      if (response.status === "PAID") setAttempt((a) => a + 1)
      else setPaying(response.paymentToken)
    } catch (error) {
      const key = checkoutErrorKey(error)
      setFailure(key)
      // Le montant a changé : on le relit pour que le prochain clic porte le nouveau total.
      if (key === "amountChanged") setAttempt((a) => a + 1)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <PageHeader title={t("title")} meta={<Badge variant={BADGES[sub.status]}>{t(`status.${sub.status}`)}</Badge>} />
      <p className="max-w-2xl text-sm text-muted-foreground">{t(`intro.${sub.status}`, { date })}</p>

      <Card>
        <CardHeader>
          <CardTitle>{t("plan.title")}</CardTitle>
        </CardHeader>
        <CardContent className="flex flex-col gap-5">
          <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 text-sm">
            <Row label={t("plan.name")}>{sub.planName}</Row>
            {shown && (
              <>
                <Row label={t("plan.price")}>{formatMoney(shown.amount, shown.currency)}</Row>
                <Row label={t("plan.fee")}>{formatMoney(shown.feeAmount, shown.currency)}</Row>
              </>
            )}
            {gross !== undefined && currency && <Row label={t("plan.total")}>{formatMoney(gross, currency)}</Row>}
            {sub.openCharge && (
              <Row label={t("plan.openCharge")}>
                {day(sub.openCharge.periodStart)} – {day(sub.openCharge.periodEnd)}
              </Row>
            )}
            {sub.trialEndsAt && sub.status === "TRIALING" && (
              <Row label={t("plan.trialEnds")}>{day(sub.trialEndsAt)}</Row>
            )}
            {sub.currentPeriodEnd && sub.status !== "TRIALING" && sub.status !== "TRIAL_ENDED" && (
              <Row label={t("plan.periodEnd")}>{day(sub.currentPeriodEnd)}</Row>
            )}
            {sub.graceEndsAt && sub.status === "PAST_DUE" && (
              <Row label={t("plan.graceEnds")}>{day(sub.graceEndsAt)}</Row>
            )}
          </dl>

          {sub.upcomingPrice && (
            <div className="text-sm">
              <p className="font-medium">
                {t("plan.upcoming", {
                  date: day(sub.upcomingPrice.validFrom),
                  amount: formatMoney(sub.upcomingPrice.amount, sub.upcomingPrice.currency),
                })}
              </p>
              <p className="text-muted-foreground">{t("plan.upcomingHint")}</p>
            </div>
          )}

          {paying ? (
            <PaymentProgress token={paying} onSettled={() => setAttempt((a) => a + 1)} />
          ) : (
            <Payment
              owner={owner}
              available={sub.paymentAvailable}
              payable={payable}
              amount={gross !== undefined && currency ? formatMoney(gross, currency) : undefined}
              busy={busy}
              failure={failure}
              onPay={() => void pay()}
            />
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>{t("quotas.title")}</CardTitle>
        </CardHeader>
        <CardContent>
          <ul className="flex flex-col gap-1 text-sm">
            <li>
              {unlimitedProducts(sub.quotas.products.max)
                ? t("quotas.productsUnlimited", { used: sub.quotas.products.used })
                : t("quotas.products", { used: sub.quotas.products.used, max: sub.quotas.products.max })}
            </li>
            <li>
              {sub.quotas.maxStaff == null
                ? t("quotas.noStaffLimit")
                : t("quotas.staff", { count: sub.quotas.maxStaff })}
            </li>
          </ul>
        </CardContent>
      </Card>

      {owner && <Invoices shopId={shopId} />}
    </>
  )
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <>
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium tabular">{children}</dd>
    </>
  )
}

function Payment({
  owner,
  available,
  payable,
  amount,
  busy,
  failure,
  onPay,
}: {
  owner: boolean
  available: boolean
  payable: boolean
  amount?: string
  busy: boolean
  failure?: CheckoutErrorKey
  onPay: () => void
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.plans" })
  if (!owner) return <p className="text-sm text-muted-foreground">{t("ownerOnly")}</p>
  if (!available) return <p className="text-sm text-muted-foreground">{t("paymentUnavailable")}</p>
  if (!payable || !amount) return null
  return (
    <div className="flex flex-col items-start gap-3">
      {failure && (
        <p role="alert" className="text-sm text-danger">
          {t(`errors.${failure}`)}
        </p>
      )}
      <Button disabled={busy} onClick={onPay}>
        {t("pay", { amount })}
      </Button>
    </div>
  )
}
