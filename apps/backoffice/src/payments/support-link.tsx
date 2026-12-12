import { useTranslation } from "react-i18next"
import { SITE_URL } from "../api"

export function SupportLink() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  return (
    <a href={`${SITE_URL}/aide#contact-support`} className="font-medium underline underline-offset-2">
      {t("support")}
    </a>
  )
}
