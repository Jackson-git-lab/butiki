import { NoticeBar } from "@butiki/ui/components/notice-bar"
import { Button } from "@butiki/ui/components/ui/button"
import { Alert02Icon, Clock01Icon } from "@hugeicons/core-free-icons"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useLocation } from "react-router"
import { isShopOwner } from "../orders/refunds-api"
import { currentShop } from "../settings/settings-api"
import { daysLeft, formatDay } from "./dates"
import { getSubscription, type Subscription } from "./subscription-api"

/** L'abonnement de la boutique et le droit de payer, pour les bandeaux ; rien si l'un des appels échoue. */
function useSubscriptionNotice() {
  const [state, setState] = useState<{ subscription?: Subscription; owner: boolean; moderated: boolean }>()
  useEffect(() => {
    let active = true
    void (async () => {
      try {
        const shop = await currentShop()
        if (!shop?.id) return
        // La modération passe avant l'abonnement, même si celui-ci ne répond pas.
        const moderated = !!shop.moderation && shop.moderation !== "ACTIVE"
        if (moderated) {
          if (active) setState({ owner: false, moderated })
          return
        }
        // L'abonnement est au propriétaire seul : pas d'appel pour un employé.
        const owner = await isShopOwner()
        if (!owner) return
        const subscription = await getSubscription(shop.id)
        if (active) setState({ subscription, owner, moderated })
      } catch {
        // Un bandeau manquant ne doit jamais gêner le reste du back-office.
      }
    })()
    return () => {
      active = false
    }
  }, [])
  return state
}

/**
 * Bandeau de modération, d'essai, de grâce ou de pause sous la barre du haut (un seul à la fois). Les employés ne voient que la modération ;
 * l'abonnement est l'affaire du propriétaire.
 */
export function SubscriptionNotice() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.plans.notice" })
  const state = useSubscriptionNotice()
  const { pathname } = useLocation()
  if (!state || pathname === "/offres") return null
  const { subscription, owner, moderated } = state
  if (moderated) {
    return (
      <NoticeBar tone="warning" icon={Alert02Icon}>
        {t("moderated")}
      </NoticeBar>
    )
  }
  if (!subscription) return null
  const action = owner && (
    <Button asChild size="sm" variant="outline">
      <Link to="/offres">{t("action")}</Link>
    </Button>
  )
  switch (subscription.status) {
    case "TRIALING":
      return subscription.trialEndsAt ? (
        <NoticeBar icon={Clock01Icon} action={action}>
          {t("TRIALING", { count: daysLeft(subscription.trialEndsAt) })}
        </NoticeBar>
      ) : null
    case "TRIAL_ENDED":
    case "PAUSED":
      return (
        <NoticeBar tone="warning" icon={Alert02Icon} action={action}>
          {t(subscription.status)}
        </NoticeBar>
      )
    case "PAST_DUE":
      return (
        <NoticeBar tone="warning" icon={Alert02Icon} action={action}>
          {t("PAST_DUE", { date: subscription.graceEndsAt ? formatDay(subscription.graceEndsAt, i18n.language) : "" })}
        </NoticeBar>
      )
    default:
      return null
  }
}
