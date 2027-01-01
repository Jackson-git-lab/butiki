import type { Metadata } from "next"
import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { loadProduct, loadShop } from "../../../../../lib/storefront"
import { sendReport } from "./actions"

type Props = {
  params: Promise<{ slug: string }>
  searchParams: Promise<{ produit?: string; envoye?: string; erreur?: string }>
}

const REASONS = ["PROHIBITED", "COUNTERFEIT", "FRAUD", "DANGEROUS", "OFFENSIVE", "OTHER"] as const
const CONTROL =
  "w-full rounded-[var(--shop-radius)] border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.report")
  return { title: t("title"), robots: { index: false, follow: false } }
}

/** « Signaler » un produit ou la boutique : un formulaire simple, sans compte et sans script. */
export default async function ReportPage({ params, searchParams }: Props) {
  const [{ slug }, { produit, envoye, erreur }, t] = await Promise.all([
    params,
    searchParams,
    getTranslations("vitrine.report"),
  ])
  const shop = await loadShop(slug)
  if (!shop?.published) notFound()
  const product = produit ? (await loadProduct(slug, produit))?.product : undefined

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6 px-5 pt-10">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t("title")}</h1>
      {envoye ? (
        <>
          <p role="status">{t("sent")}</p>
          <a href="/" className="inline-flex min-h-11 items-center self-start underline underline-offset-4">
            {t("back")}
          </a>
        </>
      ) : (
        <>
          <p className="font-medium">
            {product ? t("product", { name: product.name ?? "" }) : t("shop", { name: shop.name ?? "" })}
          </p>
          <p className="text-muted-foreground">{t("intro")}</p>
          {erreur && (
            <p role="alert" className="text-danger">
              {t("failed")}
            </p>
          )}
          <form action={sendReport} className="flex flex-col gap-5">
            <input type="hidden" name="slug" value={slug} />
            {product && <input type="hidden" name="product" value={product.id} />}
            <label className="flex flex-col gap-1.5 text-sm font-medium">
              {t("reasonLabel")}
              <select name="reason" required className={`h-12 ${CONTROL}`}>
                {REASONS.map((reason) => (
                  <option key={reason} value={reason}>
                    {t(`reason.${reason}`)}
                  </option>
                ))}
              </select>
            </label>
            <div className="flex flex-col gap-1.5">
              <label htmlFor="report-comment" className="text-sm font-medium">
                {t("comment")}
              </label>
              <textarea
                id="report-comment"
                name="comment"
                maxLength={300}
                rows={4}
                aria-describedby="report-comment-hint"
                className={`py-2 ${CONTROL}`}
              />
              <p id="report-comment-hint" className="text-sm text-muted-foreground">
                {t("commentHint")}
              </p>
            </div>
            <p className="text-sm text-muted-foreground">{t("privacy")}</p>
            <button
              type="submit"
              className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white"
            >
              {t("submit")}
            </button>
          </form>
        </>
      )}
    </div>
  )
}
