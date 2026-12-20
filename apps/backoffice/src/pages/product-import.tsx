import { ArrowLeft01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Button } from "@butiki/ui/components/ui/button"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { ProductImport } from "../products/import/product-import"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

/** « Importer des produits » : produits en masse depuis un fichier CSV (offres Pro et Business). */
export function ProductImportPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.productImport" })
  const shop = useCurrentShop()
  return (
    <div className="flex max-w-3xl flex-col gap-5">
      <Link
        to="/produits"
        className="inline-flex items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
      >
        <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" aria-hidden />
        {t("back")}
      </Link>
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <p className="text-sm text-muted-foreground">{t("intro")}</p>
      {shop.kind === "loading" && <Skeleton className="h-40 rounded-xl" aria-busy="true" />}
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
      {shop.kind === "ready" && <ProductImport shopId={shop.shop.id!} />}
    </div>
  )
}
