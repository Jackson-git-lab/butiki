import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { listProducts, type Product, type ProductPage } from "../products/products-api"
import { useCurrentShop } from "../products/use-shop"
import { ShareActions } from "../share/share-actions"
import { productUrl, shopUrl } from "../share/share-links"
import type { Shop } from "../settings/settings-api"
import { SHOP_WIZARD } from "./sign-up"

/** Partager : le lien de la boutique, celui de chaque produit en vente, et l'affiche à imprimer. */
export function SharePage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.share" })
  const shop = useCurrentShop()
  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {shop.kind === "loading" && <Skeleton className="h-40 w-full" />}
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
      {shop.kind === "ready" && <ShareContent shop={shop.shop} />}
    </div>
  )
}

function ShareContent({ shop }: { shop: Shop }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.share" })
  const name = shop.name ?? ""
  const url = shopUrl(shop.slug ?? "")
  const online = shop.status === "PUBLISHED"
  return (
    <>
      {!online && (
        <p role="status" className="rounded-xl bg-muted px-4 py-3 text-sm">
          {t("offline")}{" "}
          <Link to="/parametres" className="font-medium underline underline-offset-2">
            {t("offlineLink")}
          </Link>
        </p>
      )}
      <Card className="gap-4 p-6">
        <CardHeader className="p-0">
          <CardTitle>{t("shop.title")}</CardTitle>
          <CardDescription>{t("shop.description")}</CardDescription>
        </CardHeader>
        <p className="text-lg font-medium break-all">{url}</p>
        <ShareActions name={name} url={url} message={t("shop.message", { name })} />
        <Button asChild variant="secondary" className="self-start">
          <Link to="/partager/affiche">{t("poster.open")}</Link>
        </Button>
      </Card>
      {shop.id && <ProductLinks shop={shop} shopId={shop.id} />}
    </>
  )
}

type ListState = { kind: "loading" } | { kind: "error" } | { kind: "ready"; items: Product[]; page: ProductPage }

/** Les produits en vente : ceux d'un brouillon ou archivés n'ont pas de page publique à partager. */
function ProductLinks({ shop, shopId }: { shop: Shop; shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.share" })
  const [state, setState] = useState<ListState>({ kind: "loading" })
  const [page, setPage] = useState(0)

  useEffect(() => {
    let active = true
    listProducts(shopId, { status: "ACTIVE", page })
      .then((result) => {
        if (!active) return
        setState((previous) => ({
          kind: "ready",
          page: result,
          items: [...(page > 0 && previous.kind === "ready" ? previous.items : []), ...(result.items ?? [])],
        }))
      })
      .catch(() => active && setState({ kind: "error" }))
    return () => {
      active = false
    }
  }, [shopId, page])

  return (
    <section aria-labelledby="share-products" className="flex flex-col gap-3">
      <h2 id="share-products" className="text-xl font-semibold">
        {t("products.title")}
      </h2>
      {state.kind === "loading" && <Skeleton className="h-24 w-full" />}
      {state.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("errors.generic")}
        </p>
      )}
      {state.kind === "ready" && state.items.length === 0 && (
        <p className="text-muted-foreground">{t("products.empty")}</p>
      )}
      {state.kind === "ready" && (
        <ul className="flex flex-col gap-3">
          {state.items.map((product) => {
            const price = formatMoney(product.priceAmount ?? 0, product.currency ?? shop.currency ?? "XOF")
            const name = product.name ?? ""
            return (
              <li key={product.id}>
                <Card className="gap-3 p-4">
                  <div className="flex flex-wrap items-baseline justify-between gap-2">
                    <h3 className="font-medium">{name}</h3>
                    <span className="text-sm text-muted-foreground tabular-nums">{price}</span>
                  </div>
                  <ShareActions
                    name={name}
                    url={productUrl(shop.slug ?? "", product.id!)}
                    message={t("products.message", { name, price, shop: shop.name ?? "" })}
                  />
                </Card>
              </li>
            )
          })}
        </ul>
      )}
      {state.kind === "ready" && page + 1 < (state.page.totalPages ?? 0) && (
        <Button variant="outline" className="self-start" onClick={() => setPage(page + 1)}>
          {t("products.more")}
        </Button>
      )}
    </section>
  )
}
