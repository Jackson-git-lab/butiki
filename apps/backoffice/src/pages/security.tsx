import { useTranslation } from "react-i18next"
import { DevicesCard } from "../security/devices-card"
import { TwoStepCard } from "../security/two-step-card"

/** Sécurité du compte, pour le propriétaire comme pour les employés. */
export function SecurityPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.security" })
  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <DevicesCard />
      <TwoStepCard />
    </div>
  )
}
