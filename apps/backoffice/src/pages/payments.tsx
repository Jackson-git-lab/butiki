import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useCallback, useEffect, useState, type ComponentProps } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { AuthError } from "../auth/auth-api"
import { AccountForm } from "../payments/account-form"
import {
  getPaymentAccount,
  getPaymentOptions,
  requestVerification,
  type PaymentAccount,
  type PaymentAccountOptions,
} from "../payments/payments-api"
import { SupportLink } from "../payments/support-link"
import { useCurrentShop } from "../products/use-shop"
import type { Shop } from "../settings/settings-api"
import { SHOP_WIZARD } from "./sign-up"

type Failure = "generic" | "ownerOnly" | "countryUnavailable"

const failureOf = (err: unknown): Failure => {
  const code = err instanceof AuthError && err.failure.kind === "problem" ? err.failure.code : null
  if (code === "auth.forbidden") return "ownerOnly"
  return code === "payment-account.country-unavailable" ? "countryUnavailable" : "generic"
}

/** Paiement en ligne : activation du compte qui reçoit les paiements Wave, puis suivi de sa vérification. */
export function PaymentsPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <p className="max-w-2xl text-sm text-muted-foreground">{t("description")}</p>
      {shop.kind === "loading" && <p className="text-muted-foreground">{t("loading")}</p>}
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
      {shop.kind === "ready" && <PaymentSettings shop={shop.shop} />}
    </div>
  )
}

function FailureMessage({ failure }: { failure: Failure }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  return (
    <p role="alert" className={failure === "generic" ? "text-danger" : "text-muted-foreground"}>
      {failure === "generic" ? t("errors.generic") : t(failure)}
    </p>
  )
}

function PaymentSettings({ shop }: { shop: Shop }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  const shopId = shop.id!
  const [account, setAccount] = useState<PaymentAccount | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)

  const load = useCallback(
    () =>
      getPaymentAccount(shopId)
        .then(setAccount)
        .catch((err) => setFailure(failureOf(err))),
    [shopId],
  )
  useEffect(() => {
    void load()
  }, [load])

  if (failure) return <FailureMessage failure={failure} />
  if (!account) return <p className="text-muted-foreground">{t("loading")}</p>

  // Rien n'est encore créé chez le prestataire : le formulaire reste à envoyer.
  const needsForm = account.status === "NOT_STARTED" || account.status === "DRAFT"

  return (
    <>
      <StatusCard shopId={shopId} account={account} onChange={setAccount} onReload={load} />
      {needsForm && <FormSection shop={shop} onOpened={setAccount} onAlreadyActive={() => void load()} />}
    </>
  )
}

function FormSection({
  shop,
  onOpened,
  onAlreadyActive,
}: {
  shop: Shop
  onOpened: (account: PaymentAccount) => void
  onAlreadyActive: () => void
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  const [options, setOptions] = useState<PaymentAccountOptions | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)

  useEffect(() => {
    let active = true
    getPaymentOptions(shop.id!)
      .then((loaded) => active && setOptions(loaded))
      .catch((err) => active && setFailure(failureOf(err)))
    return () => {
      active = false
    }
  }, [shop.id])

  if (failure) return <FailureMessage failure={failure} />
  if (!options) return <p className="text-muted-foreground">{t("loading")}</p>
  return (
    <AccountForm
      shopId={shop.id!}
      shopName={shop.name ?? ""}
      options={options}
      onOpened={onOpened}
      onAlreadyActive={onAlreadyActive}
    />
  )
}

type Variant = ComponentProps<typeof Badge>["variant"]

const STATUSES = {
  NOT_STARTED: { label: "toComplete", hint: "toCompleteHint", variant: "warning" },
  DRAFT: { label: "toComplete", hint: "toCompleteHint", variant: "warning" },
  ONBOARDED: { label: "toComplete", hint: "onboardedHint", variant: "warning" },
  KYC_PENDING: { label: "checking", hint: "pendingHint", variant: "info" },
  KYC_SUBMITTED: { label: "checking", hint: "submittedHint", variant: "info" },
  KYC_FAILED: { label: "refused", hint: "refusedHint", variant: "danger" },
  READY: { label: "ready", hint: "readyHint", variant: "success" },
  SUSPENDED: { label: "suspended", hint: "suspendedHint", variant: "danger" },
  CLOSED: { label: "closed", hint: "closedHint", variant: "warning" },
} as const satisfies Record<PaymentAccount["status"], { label: string; hint: string; variant: Variant }>

const ACTIONS = {
  ONBOARDED: "continue",
  KYC_PENDING: "continue",
  KYC_SUBMITTED: "refresh",
  KYC_FAILED: "retry",
} as const

function StatusCard({
  shopId,
  account,
  onChange,
  onReload,
}: {
  shopId: string
  account: PaymentAccount
  onChange: (account: PaymentAccount) => void
  onReload: () => Promise<void>
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  const [busy, setBusy] = useState(false)
  const [countryClosed, setCountryClosed] = useState(false)
  const status = STATUSES[account.status]
  const action = account.status in ACTIONS ? ACTIONS[account.status as keyof typeof ACTIONS] : null
  // Des documents déjà envoyés n'ont pas à l'être une seconde fois.
  const link = account.status === "KYC_SUBMITTED" ? undefined : account.complianceUrl

  async function verify() {
    setBusy(true)
    try {
      onChange(await requestVerification(shopId))
    } catch (err) {
      const code = err instanceof AuthError && err.failure.kind === "problem" ? err.failure.code : null
      if (code === "payment-account.already-active") await onReload()
      else if (code === "payment-account.incomplete") onChange({ status: "DRAFT" })
      else if (code === "payment-account.country-unavailable") setCountryClosed(true)
      else toast.error(t(code === "payment-account.busy" ? "errors.busy" : "errors.generic"))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex flex-wrap items-center gap-2">
          {t("status.title")}
          <Badge variant={status.variant}>{t(`status.${status.label}`)}</Badge>
        </CardTitle>
        <CardDescription>{t(`status.${status.hint}`)}</CardDescription>
      </CardHeader>
      {(account.payoutNumberMasked || action || account.status === "SUSPENDED") && (
        <CardContent className="flex flex-col items-start gap-3">
          {account.payoutNumberMasked && (
            <p className="text-sm font-medium tabular">{t("status.number", { number: account.payoutNumberMasked })}</p>
          )}
          {countryClosed && (
            <Alert>
              <AlertDescription>{t("countryUnavailable")}</AlertDescription>
            </Alert>
          )}
          {link ? (
            <Button asChild>
              <a href={link}>{t("actions.open")}</a>
            </Button>
          ) : (
            action && (
              <Button
                variant={action === "refresh" ? "outline" : "default"}
                disabled={busy}
                onClick={() => void verify()}
              >
                {t(`actions.${action}`)}
              </Button>
            )
          )}
          {account.status === "SUSPENDED" && <SupportLink />}
        </CardContent>
      )}
    </Card>
  )
}
