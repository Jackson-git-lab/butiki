import { Empty, EmptyDescription, EmptyHeader, EmptyTitle } from "@butiki/ui/components/ui/empty"
import { useTranslation } from "react-i18next"

export function ShopsPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.shops" })
  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <Empty className="border">
        <EmptyHeader>
          <EmptyTitle>{t("emptyTitle")}</EmptyTitle>
          <EmptyDescription>{t("emptyDescription")}</EmptyDescription>
        </EmptyHeader>
      </Empty>
    </div>
  )
}
