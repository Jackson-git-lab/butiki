import { Button } from "@butiki/ui/components/ui/button"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { formatDate } from "../orders/order-errors"
import { errorKey, revokeConsent, type Customer, type ErrorKey } from "./customers-api"

type Props = { shopId: string; customer: Customer; onChanged: (customer: Customer) => void }

/** Consentements marketing : le client les donne à la commande, le commerçant ne peut que les retirer. */
export function CustomerConsents({ shopId, customer, onChanged }: Props) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.customers.consent" })
  const { t: tAll } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const [busy, setBusy] = useState<"sms" | "email">()
  const [failure, setFailure] = useState<ErrorKey | null>(null)

  const channels = [
    { id: "sms", given: customer.smsMarketingConsent, at: customer.smsConsentChangedAt },
    { id: "email", given: customer.emailMarketingConsent, at: customer.emailConsentChangedAt },
  ] as const

  async function revoke(channel: "sms" | "email") {
    setBusy(channel)
    setFailure(null)
    try {
      onChanged(await revokeConsent(shopId, customer.id, channel))
      toast.success(t("revoked", { channel: t(`channel.${channel}`) }))
    } catch (err) {
      setFailure(errorKey(err))
    } finally {
      setBusy(undefined)
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <p className="text-sm text-muted-foreground">{t("hint")}</p>
      <ul className="flex flex-col divide-y divide-border/70">
        {channels.map(({ id, given, at }) => (
          <li key={id} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
            <div className="flex min-w-0 flex-col gap-0.5">
              <span className="text-sm font-medium">{t(`channel.${id}`)}</span>
              <span className="text-sm text-muted-foreground">
                {given
                  ? t("given", { date: at ? formatDate(at, i18n.language) : "" })
                  : at
                    ? t("withdrawn", { date: formatDate(at, i18n.language) })
                    : t("never")}
              </span>
            </div>
            {given && (
              <Button
                variant="outline"
                className="min-h-11"
                disabled={busy === id}
                aria-label={t("revokeLabel", { channel: t(`channel.${id}`) })}
                onClick={() => void revoke(id)}
              >
                {t("revoke")}
              </Button>
            )}
          </li>
        ))}
      </ul>
      {failure && (
        <p role="alert" className="text-sm text-danger">
          {tAll(failure)}
        </p>
      )}
    </div>
  )
}
