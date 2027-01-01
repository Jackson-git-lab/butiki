import { useTranslation } from "react-i18next"
import { ShopsPage } from "../shops/shops-page"
import { Overview } from "./overview"

/** Accueil : le tableau de bord, puis les boutiques. */
export function HomePage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.overview" })
  return (
    <div className="flex min-w-0 flex-col gap-10">
      <div className="flex min-w-0 flex-col gap-6">
        <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
        <Overview />
      </div>
      <ShopsPage heading="h2" />
    </div>
  )
}
