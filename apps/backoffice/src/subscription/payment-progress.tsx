import { Button } from "@butiki/ui/components/ui/button"
import { Spinner } from "@butiki/ui/components/ui/spinner"
import { Alert02Icon, CheckmarkCircle02Icon, Clock01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { nextPollDelay, paymentScreen, trustedPaymentUrl, type PaymentScreen } from "./payment-state"
import { readPayment, retryPayment, type PaymentState } from "./subscription-api"

const TONES = {
  success: "bg-success-soft text-success",
  warning: "bg-warning-soft text-warning",
  danger: "bg-danger-soft text-danger",
} as const

/**
 * Suit un paiement d'abonnement chez Paiements : demande en cours, attente de Wave, réussi, échoué. L'état vient
 * toujours de Paiements, jamais de l'adresse par laquelle on est revenu.
 */
export function PaymentProgress({
  token,
  onSettled,
}: {
  token: string
  /** Appelé une fois quand le paiement est réussi : l'abonnement va changer. */
  onSettled?: () => void
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.plans.payment" })
  const [attempt, setAttempt] = useState(0)
  const [state, setState] = useState<{ payment: PaymentState | null; elapsed: number; busy?: boolean }>({
    payment: null,
    elapsed: 0,
  })
  const settled = useRef(onSettled)
  useEffect(() => {
    settled.current = onSettled
  })

  useEffect(() => {
    let active = true
    let timer: ReturnType<typeof setTimeout> | undefined
    const startedAt = Date.now()
    const poll = async () => {
      const result = await readPayment(token)
      if (!active) return
      const payment = result.kind === "ok" ? result.data : null
      const elapsed = Date.now() - startedAt
      setState({ payment, elapsed })
      if (payment?.status === "SUCCEEDED") settled.current?.()
      // Une lecture refusée (trop de demandes, panne) ne change rien à l'écran : on relit plus tard.
      const delay = result.kind === "busy" || result.kind === "error" ? 5_000 : nextPollDelay(payment, elapsed)
      if (delay !== null) timer = setTimeout(() => void poll(), delay)
    }
    void poll()
    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [token, attempt])

  const screen = paymentScreen(state.payment, state.elapsed)

  async function retry() {
    setState((s) => ({ ...s, busy: true }))
    await retryPayment(token)
    setState({ payment: null, elapsed: 0 })
    setAttempt((a) => a + 1)
  }

  const waitUrl = state.payment?.redirectUrl ? trustedPaymentUrl(state.payment.redirectUrl) : null
  return (
    <div
      className="flex flex-col items-center gap-3 py-4 text-center"
      role={screen === "failed" || screen === "unavailable" || screen === "mismatch" ? "alert" : "status"}
      aria-live="polite"
    >
      <ScreenIcon screen={screen} />
      <h2 className="font-display text-lg font-semibold">{t(`${screen}.title`)}</h2>
      <p className="max-w-md text-sm text-muted-foreground">{t(`${screen}.description`)}</p>
      {(screen === "opening" || screen === "waiting") && <Spinner className="size-5 text-muted-foreground" />}
      {screen === "waiting" && waitUrl && (
        <Button asChild>
          <a href={waitUrl} rel="noreferrer">
            {t("openWave")}
          </a>
        </Button>
      )}
      {(screen === "failed" || screen === "timeout") && state.payment?.retryable && (
        <Button disabled={state.busy} onClick={() => void retry()}>
          {t("retry")}
        </Button>
      )}
    </div>
  )
}

const ICONS: Record<PaymentScreen, { icon: IconSvgElement; tone: keyof typeof TONES }> = {
  opening: { icon: Clock01Icon, tone: "warning" },
  waiting: { icon: Clock01Icon, tone: "warning" },
  success: { icon: CheckmarkCircle02Icon, tone: "success" },
  failed: { icon: Alert02Icon, tone: "danger" },
  timeout: { icon: Alert02Icon, tone: "warning" },
  unavailable: { icon: Alert02Icon, tone: "danger" },
  mismatch: { icon: Alert02Icon, tone: "danger" },
}

function ScreenIcon({ screen }: { screen: PaymentScreen }) {
  const { icon, tone } = ICONS[screen]
  return (
    <span className={`grid size-12 place-items-center rounded-full ${TONES[tone]}`}>
      <HugeiconsIcon icon={icon} strokeWidth={2} className="size-6" />
    </span>
  )
}
