import { COUNTRIES } from "@butiki/ui/lib/countries"
import { formatMoney } from "@butiki/ui/lib/utils"
import type { Metadata } from "next"
import { getLocale, getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { shopMarket } from "../../../../../../lib/market"
import { loadShop, loadTracking } from "../../../../../../lib/storefront"
import { statusLabelKey, trackingSteps } from "../../../../../../lib/tracking"

type Props = { params: Promise<{ slug: string; token: string }> }

/** Le statut change et le lien est un secret : jamais de page en cache. */
export const dynamic = "force-dynamic"

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.tracking")
  return {
    title: t("title"),
    // Ni indexée, ni suivie ; et l'adresse (qui contient le jeton) n'est pas transmise aux sites liés.
    robots: { index: false, follow: false },
    referrer: "no-referrer",
  }
}

/**
 * Suivi d'une commande par son lien : statut, étapes, articles et total, sans aucune donnée personnelle. Le lien
 * n'est valable que sur le domaine de la boutique qui a pris la commande.
 */
export default async function TrackingPage({ params }: Props) {
  const { slug, token } = await params
  const [result, shop, t, locale] = await Promise.all([
    loadTracking(token),
    loadShop(slug),
    getTranslations("vitrine.tracking"),
    getLocale(),
  ])
  if (result.kind === "busy") {
    return (
      <div className="mx-auto flex min-h-[50svh] max-w-2xl flex-col justify-center gap-4 px-6">
        <h1 className="text-3xl font-semibold tracking-tight">{t("busyTitle")}</h1>
        <p className="text-muted-foreground">{t("busyDescription")}</p>
      </div>
    )
  }
  // Un jeton d'une autre boutique est refusé comme un jeton inconnu : même réponse dans les deux cas.
  if (result.kind === "missing" || !shop || result.order.shopSlug !== slug) notFound()

  const order = result.order
  const { country, currency } = shopMarket(shop)
  const timeZone = COUNTRIES.find((c) => c.code === country)?.timeZone
  const date = new Intl.DateTimeFormat(locale, { dateStyle: "medium", timeStyle: "short", timeZone })
  const steps = trackingSteps(order)
  const labelOf = (status: (typeof steps)[number]["status"]) =>
    t(`status.${statusLabelKey(status, order.deliveryMethod)}`)
  const current = order.status

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-6 px-5 pt-8 md:px-10">
      <div className="flex flex-col gap-2">
        <p className="text-sm text-muted-foreground">{t("title")}</p>
        <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">
          {t("number", { number: order.number })}
        </h1>
        {order.shopName && <p className="text-sm text-muted-foreground">{t("shop", { shop: order.shopName })}</p>}
      </div>

      <section aria-live="polite" className="flex flex-col gap-4 rounded-[var(--shop-radius)] bg-card p-5">
        <p className="text-xl font-semibold">{labelOf(current)}</p>
        <ol aria-label={t("stepsLabel")} className="flex flex-col">
          {steps.map((step, index) => (
            <li
              key={step.status}
              aria-current={step.state === "current" && current !== "DELIVERED" ? "step" : undefined}
              className="relative flex gap-3 pb-5 last:pb-0"
            >
              <span className="flex flex-col items-center" aria-hidden>
                <span
                  className={`size-3 rounded-full ${
                    step.state === "todo" ? "border-2 border-border bg-background" : "bg-[var(--shop-color)]"
                  }`}
                />
                {index < steps.length - 1 && <span className="mt-1 w-px flex-1 bg-border" />}
              </span>
              <span className="-mt-1 flex flex-col">
                <span className={step.state === "todo" ? "text-muted-foreground" : "font-medium"}>
                  {labelOf(step.status)}
                  {step.state === "current" && current !== "DELIVERED" && (
                    <span className="sr-only"> ({t("stepCurrent")})</span>
                  )}
                </span>
                {step.at && (
                  <time dateTime={step.at} className="text-sm text-muted-foreground">
                    {date.format(new Date(step.at))}
                  </time>
                )}
              </span>
            </li>
          ))}
        </ol>
      </section>

      <section aria-label={t("itemsTitle")} className="flex flex-col gap-3 rounded-[var(--shop-radius)] bg-card p-5">
        <h2 className="text-base font-semibold">
          {t("itemsTitle")}{" "}
          <span className="font-normal text-muted-foreground">· {t("items", { count: order.itemCount })}</span>
        </h2>
        <ul className="flex flex-col gap-1 text-sm">
          {order.items.map((item, index) => (
            <li key={index}>
              {item.variantLabel
                ? t("itemVariant", { name: item.name, variant: item.variantLabel, quantity: item.quantity })
                : t("item", { name: item.name, quantity: item.quantity })}
            </li>
          ))}
        </ul>
        <p className="text-sm text-muted-foreground">
          {order.pickupName
            ? t("pickupPoint", { name: order.pickupName, address: order.pickupAddress ?? "" })
            : t(`delivery.${order.deliveryMethod}`)}
        </p>
        <p className="flex justify-between border-t border-border pt-3 font-semibold">
          <span>{t("total")}</span>
          <span>{formatMoney(order.totalAmount, order.currency || currency)}</span>
        </p>
      </section>

      <p className="text-sm text-muted-foreground">{t("privacy")}</p>
      {order.smsStopToken && (
        <a href={`/stop/${order.smsStopToken}`} className="self-start text-sm underline underline-offset-4">
          {t("stopSms")}
        </a>
      )}
      <a href="/produits" className="self-start underline underline-offset-4">
        {t("backToShop")}
      </a>
    </div>
  )
}
