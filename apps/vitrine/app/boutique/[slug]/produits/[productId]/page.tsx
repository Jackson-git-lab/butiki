import { formatMoney } from "@butiki/ui/lib/utils"
import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { loadProduct, loadShop } from "../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string; productId: string }> }

export const revalidate = 60

export function generateStaticParams() {
  return []
}

export async function generateMetadata({ params }: Props) {
  const { slug, productId } = await params
  const [shop, detail] = await Promise.all([loadShop(slug), loadProduct(slug, productId)])
  const product = detail?.product
  if (!product) return {}
  return {
    title: `${product.name} · ${shop?.name ?? ""}`,
    description: product.description?.slice(0, 160),
    openGraph: { title: product.name, images: product.images?.[0]?.url },
  }
}

/** Fiche produit : photos, prix, options et leur disponibilité, description, caractéristiques. */
export default async function ProductPage({ params }: Props) {
  const { slug, productId } = await params
  const [shop, detail, t] = await Promise.all([
    loadShop(slug),
    loadProduct(slug, productId),
    getTranslations("vitrine.product"),
  ])
  const product = detail?.product
  if (!shop?.published || !product) notFound()

  const images = product.images ?? []
  const options = Object.entries(product.options ?? {})
  const variants = detail.variants ?? []
  const attributes = Object.entries(detail.attributes ?? {})
  const onSale = product.compareAtAmount != null && product.compareAtAmount > (product.priceAmount ?? 0)
  const prices = variants.map((v) => v.priceAmount ?? 0)
  const from = prices.length && Math.min(...prices) !== Math.max(...prices) ? Math.min(...prices) : null
  const phone = shop.theme?.contact?.phone?.replace(/[^\d]/g, "")
  // Données structurées : le prix et la disponibilité s'affichent dans les résultats de recherche.
  const structured = {
    "@context": "https://schema.org",
    "@type": "Product",
    name: product.name,
    description: product.description,
    image: images.map((i) => i.url),
    offers: {
      "@type": "Offer",
      price: product.priceAmount,
      priceCurrency: product.currency ?? "XOF",
      availability: product.inStock ? "https://schema.org/InStock" : "https://schema.org/OutOfStock",
    },
  }

  return (
    <article className="mx-auto grid w-full max-w-7xl gap-8 px-5 pt-8 md:grid-cols-2 md:gap-12 md:px-10">
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(structured).replace(/</g, "\\u003c") }}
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
              {from != null ? t("from", { price: formatMoney(from) }) : formatMoney(product.priceAmount ?? 0)}
            </span>
            {onSale && (
              <s className="text-base text-muted-foreground">
                <span className="sr-only">{t("priceBefore")}</span>
                {formatMoney(product.compareAtAmount!)}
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

        {options.map(([name, values]) => (
          <fieldset key={name} className="flex flex-col gap-2">
            <legend className="mb-2 text-sm font-semibold">{name}</legend>
            <ul className="flex flex-wrap gap-2">
              {values.map((value) => {
                const available = variants.some((v) => v.options?.[name] === value && v.inStock)
                return (
                  <li
                    key={value}
                    className={
                      available
                        ? "inline-flex h-10 items-center rounded-[var(--shop-radius)] px-4 text-sm shadow-[inset_0_0_0_1px_var(--border)]"
                        : "inline-flex h-10 items-center rounded-[var(--shop-radius)] px-4 text-sm text-muted-foreground line-through shadow-[inset_0_0_0_1px_var(--border)]"
                    }
                  >
                    {value}
                    {!available && <span className="sr-only">{t("valueSoldOut")}</span>}
                  </li>
                )
              })}
            </ul>
          </fieldset>
        ))}

        {phone && product.inStock && (
          <a
            href={`https://wa.me/${phone}?text=${encodeURIComponent(t("whatsappMessage", { name: product.name ?? "" }))}`}
            target="_blank"
            rel="noreferrer"
            className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white"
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
      </div>
    </article>
  )
}
