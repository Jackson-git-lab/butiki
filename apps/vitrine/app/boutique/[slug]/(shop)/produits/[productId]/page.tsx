import { formatMoney } from "@butiki/ui/lib/utils"
import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { AddToCart } from "../../../../../../components/add-to-cart"
import { JsonLd } from "../../../../../../components/json-ld"
import { shopMarket } from "../../../../../../lib/market"
import { breadcrumbJsonLd, productJsonLd, productMetadata } from "../../../../../../lib/seo"
import { loadProduct, loadShop } from "../../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string; productId: string }> }

export const revalidate = 60

export function generateStaticParams() {
  return []
}

export async function generateMetadata({ params }: Props) {
  const { slug, productId } = await params
  const [shop, detail] = await Promise.all([loadShop(slug), loadProduct(slug, productId)])
  const product = detail?.product
  if (!shop || !product) return {}
  return productMetadata(shop, product)
}

/** Fiche produit : photos, prix, options et leur disponibilité, description, caractéristiques. */
export default async function ProductPage({ params }: Props) {
  const { slug, productId } = await params
  const [shop, detail, t, tShop, tReport] = await Promise.all([
    loadShop(slug),
    loadProduct(slug, productId),
    getTranslations("vitrine.product"),
    getTranslations("vitrine.shop"),
    getTranslations("vitrine.report"),
  ])
  const product = detail?.product
  if (!shop?.published || !product) notFound()

  const { currency } = shopMarket(shop)
  const images = product.images ?? []
  const variants = detail.variants ?? []
  const attributes = Object.entries(detail.attributes ?? {})
  const onSale = product.compareAtAmount != null && product.compareAtAmount > (product.priceAmount ?? 0)
  const prices = variants.map((v) => v.priceAmount ?? 0)
  const from = prices.length && Math.min(...prices) !== Math.max(...prices) ? Math.min(...prices) : null
  const phone = shop.theme?.contact?.phone?.replace(/[^\d]/g, "")
  return (
    <article className="mx-auto grid w-full max-w-7xl gap-8 px-5 pt-8 md:grid-cols-2 md:gap-12 md:px-10">
      <JsonLd data={productJsonLd(shop, detail)} />
      <JsonLd
        data={breadcrumbJsonLd(shop, [
          { name: tShop("products"), path: "/produits" },
          { name: product.name ?? "", path: `/produits/${product.id}` },
        ])}
      />
      <div className="flex flex-col gap-3">
        {images.length === 0 ? (
          <div className="aspect-square rounded-[var(--shop-radius)] bg-[#f3f2ef]" aria-hidden />
        ) : (
          images.map((image, i) => (
            <img
              key={image.mediaId}
              src={image.url}
              srcSet={image.srcset}
              sizes="(min-width: 768px) 50vw, 100vw"
              alt={i === 0 ? (product.name ?? "") : ""}
              loading={i === 0 ? "eager" : "lazy"}
              fetchPriority={i === 0 ? "high" : undefined}
              className="w-full rounded-[var(--shop-radius)] bg-[#f3f2ef] object-cover"
            />
          ))
        )}
      </div>

      <div className="flex flex-col gap-6 md:sticky md:top-8 md:self-start">
        <header className="flex flex-col gap-3">
          <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.25rem]">
            {product.name}
          </h1>
          <p className="flex items-baseline gap-3 text-xl tabular-nums">
            <span className="font-semibold">
              {from != null
                ? t("from", { price: formatMoney(from, currency) })
                : formatMoney(product.priceAmount ?? 0, currency)}
            </span>
            {onSale && (
              <s className="text-base text-muted-foreground">
                <span className="sr-only">{t("priceBefore")}</span>
                {formatMoney(product.compareAtAmount!, currency)}
              </s>
            )}
          </p>
          <p
            className={
              product.inStock
                ? product.lowStock
                  ? "font-medium text-warning"
                  : "text-muted-foreground"
                : "font-medium"
            }
          >
            {!product.inStock ? t("soldOut") : product.lowStock ? t("lowStock") : t("inStock")}
          </p>
        </header>

        <AddToCart detail={detail} />

        {phone && product.inStock && (
          <a
            href={`https://wa.me/${phone}?text=${encodeURIComponent(t("whatsappMessage", { name: product.name ?? "" }))}`}
            target="_blank"
            rel="noreferrer"
            className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] px-6 font-semibold shadow-[inset_0_0_0_1px_var(--border)]"
          >
            {t("askWhatsapp")}
          </a>
        )}

        {product.description && (
          <section className="flex flex-col gap-2">
            <h2 className="text-sm font-semibold">{t("description")}</h2>
            <p className="whitespace-pre-line text-pretty text-muted-foreground">{product.description}</p>
          </section>
        )}

        {attributes.length > 0 && (
          <section className="flex flex-col gap-2">
            <h2 className="text-sm font-semibold">{t("details")}</h2>
            <dl className="divide-y divide-border/70 text-sm">
              {attributes.map(([label, value]) => (
                <div key={label} className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)] gap-3 py-2.5">
                  <dt className="text-muted-foreground">{label}</dt>
                  <dd>{value}</dd>
                </div>
              ))}
            </dl>
          </section>
        )}

        <a
          href={`/signaler?produit=${product.id}`}
          rel="nofollow"
          className="inline-flex min-h-11 items-center self-start text-sm text-muted-foreground underline underline-offset-4"
        >
          {tReport("productLink")}
        </a>
      </div>
    </article>
  )
}
