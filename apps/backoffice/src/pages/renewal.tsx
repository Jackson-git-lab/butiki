import { Logo } from "@butiki/ui/components/logo"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useEffect, useState, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { Link, useParams, useSearchParams } from "react-router"
import { LanguageSwitch } from "../language-switch"
import { formatDay } from "../subscription/dates"
import { PAYMENT_TOKEN } from "../subscription/payment-state"
import { PaymentProgress } from "../subscription/payment-progress"
import { renewalCheckout, renewalPage, type PublicResult, type RenewalPage } from "../subscription/subscription-api"

/** Page publique, sans en-tête de back-office : on y arrive depuis un message, sans être connecté. */
function PublicFrame({ children }: { children: ReactNode }) {
  const { t } = useTranslation()
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="mx-auto flex h-14 max-w-xl items-center justify-between px-4">
        <Link to="/" aria-label={t("common.homeLink")}>
          <Logo className="h-6" />
        </Link>
        <LanguageSwitch />
      </header>
      <main className="mx-auto flex max-w-xl flex-col gap-5 px-4 py-8">{children}</main>
    </div>
  )
}

type State = { kind: "loading" } | PublicResult<RenewalPage>

/** Lien de renouvellement `/r/{jeton}` : la période due et son prix, payables par Wave sans connexion. */
export function RenewalLinkPage() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.renewal" })
  const { token = "" } = useParams()
  const [state, setState] = useState<State>({ kind: "loading" })
  const [attempt, setAttempt] = useState(0)
  const [message, setMessage] = useState<"amountChanged" | "paymentUnavailable" | "checkoutError">()
  const [busy, setBusy] = useState(false)
  const [paying, setPaying] = useState<string>()

  useEffect(() => {
    let active = true
    void renewalPage(token).then((loaded) => active && setState(loaded))
    return () => {
      active = false
    }
  }, [token, attempt])

  async function pay(page: RenewalPage) {
    setBusy(true)
    setMessage(undefined)
    const result = await renewalCheckout(token, page.grossAmount)
    setBusy(false)
    if (result.kind === "ok") return setPaying(result.data.paymentToken)
    if (result.kind === "not-found") return setAttempt((a) => a + 1)
    if (result.kind === "problem" && result.code === "subscription.amount-changed") {
      // Le total a changé : on recharge la page pour afficher le nouveau montant avant tout paiement.
      setMessage("amountChanged")
      return setAttempt((a) => a + 1)
    }
    setMessage(
      result.kind === "problem" && result.code === "subscription.payment-unavailable"
        ? "paymentUnavailable"
        : "checkoutError",
    )
  }

  return (
    <PublicFrame>
      {state.kind === "loading" && (
        <Skeleton role="status" aria-busy="true" aria-label={t("loading")} className="h-56 rounded-xl" />
      )}
      {state.kind === "not-found" && (
        <Notice title={t("notFound.title")} description={t("notFound.description")}>
          <Button asChild className="self-start">
            <Link to="/connexion">{t("backToApp")}</Link>
          </Button>
        </Notice>
      )}
      {state.kind === "busy" && <Notice title={t("busy.title")} description={t("busy.description")} />}
      {(state.kind === "error" || state.kind === "problem") && (
        <Notice title={t("error.title")} description={t("error.description")} />
      )}
      {state.kind === "ok" && (
        <Card>
          <CardHeader>
            <CardTitle className="font-display text-xl">{t("title")}</CardTitle>
            <CardDescription>{t("description")}</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-5">
            <p className="text-sm">
              <span className="font-medium">{t("plan", { name: state.data.planName })}</span>
              <br />
              <span className="text-muted-foreground">
                {t("period", {
                  start: formatDay(state.data.periodStart, i18n.language),
                  end: formatDay(state.data.periodEnd, i18n.language),
                })}
              </span>
            </p>
            {state.data.grossAmount !== undefined && state.data.currency && (
              <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 text-sm">
                <dt className="text-muted-foreground">{t("price")}</dt>
                <dd className="font-medium tabular">
                  {formatMoney(state.data.grossAmount - (state.data.feeAmount ?? 0), state.data.currency)}
                </dd>
                <dt className="text-muted-foreground">{t("fee")}</dt>
                <dd className="font-medium tabular">{formatMoney(state.data.feeAmount ?? 0, state.data.currency)}</dd>
                <dt className="text-muted-foreground">{t("total")}</dt>
                <dd className="font-medium tabular">{formatMoney(state.data.grossAmount, state.data.currency)}</dd>
              </dl>
            )}
            {paying ? (
              <PaymentProgress token={paying} />
            ) : state.data.paymentAvailable && state.data.grossAmount !== undefined && state.data.currency ? (
              <div className="flex flex-col items-start gap-3">
                {message && (
                  <p role="alert" className="text-sm text-danger">
                    {t(message)}
                  </p>
                )}
                <Button disabled={busy} onClick={() => void pay(state.data)}>
                  {busy ? t("paying") : t("pay", { amount: formatMoney(state.data.grossAmount, state.data.currency) })}
                </Button>
              </div>
            ) : (
              <p className="text-sm text-muted-foreground">{t("unavailable")}</p>
            )}
          </CardContent>
        </Card>
      )}
    </PublicFrame>
  )
}

function Notice({ title, description, children }: { title: string; description: string; children?: ReactNode }) {
  return (
    <Card role="alert" className="items-start gap-3 px-5">
      <h1 className="text-[15px] leading-tight font-semibold tracking-[-0.01em]">{title}</h1>
      <p className="text-sm text-muted-foreground">{description}</p>
      {children}
    </Card>
  )
}

/** Retour de Wave : `/r/retour?t=jeton`. La page ne croit pas l'adresse, elle interroge le statut du paiement. */
export function RenewalReturnPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.renewal" })
  const [params] = useSearchParams()
  const token = params.get("t") ?? ""
  return (
    <PublicFrame>
      <Card>
        <CardHeader>
          <CardTitle className="font-display text-xl">{t("return.title")}</CardTitle>
        </CardHeader>
        <CardContent className="flex flex-col gap-4">
          {PAYMENT_TOKEN.test(token) ? (
            <PaymentProgress token={token} />
          ) : (
            <p role="alert" className="text-sm text-muted-foreground">
              {t("return.missing")}
            </p>
          )}
          <Button asChild variant="outline" className="self-start">
            <Link to="/offres">{t("backToApp")}</Link>
          </Button>
        </CardContent>
      </Card>
    </PublicFrame>
  )
}
