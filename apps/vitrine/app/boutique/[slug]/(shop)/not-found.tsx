import { useTranslations } from "next-intl"

/** Produit ou page absente d'une boutique en ligne : on reste dans la boutique (en-tête, recherche). */
export default function ShopNotFound() {
  const t = useTranslations("vitrine")
  return (
    <div className="mx-auto flex min-h-[50svh] max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("shop.notFoundTitle")}</h1>
      <p className="text-muted-foreground">{t("notFound.description")}</p>
      <a href="/produits" className="self-start underline underline-offset-4">
        {t("shop.allProducts")}
      </a>
    </div>
  )
}
