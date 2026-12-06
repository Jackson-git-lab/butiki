import { Card, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { useTranslation } from "react-i18next"

export function DashboardPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.dashboard" })
  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <Card>
        <CardHeader>
          <CardTitle>{t("shopTitle")}</CardTitle>
          <CardDescription>{t("shopDescription")}</CardDescription>
        </CardHeader>
      </Card>
    </div>
  )
}
