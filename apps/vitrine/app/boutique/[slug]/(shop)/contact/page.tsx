import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { VerifiedBadge } from "../../../../../components/verified-badge"
import { pageMetadata } from "../../../../../lib/seo"
import { loadShop } from "../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export const revalidate = 60

export function generateStaticParams() {
  return []
}

export async function generateMetadata({ params }: Props) {
  const [shop, t] = await Promise.all([loadShop((await params).slug), getTranslations("vitrine.shop")])
  if (!shop) return {}
  return pageMetadata(shop, "/contact", { title: `${t("contact")} · ${shop.name ?? ""}` })
}

/** Page « Contact » : téléphone (appel et WhatsApp), adresse, horaires. */
export default async function ContactPage({ params }: Props) {
  const [shop, t] = await Promise.all([loadShop((await params).slug), getTranslations("vitrine.contact")])
  if (!shop?.published) notFound()
  const contact = shop.theme?.contact
  const digits = contact?.phone?.replace(/[^\d]/g, "")
  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-8 px-5 pt-10">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t("title")}</h1>
      {shop.identityVerified && <VerifiedBadge />}
      {!contact ? (
        <p className="text-muted-foreground">{t("none")}</p>
      ) : (
        <dl className="flex flex-col gap-6 text-lg">
          {contact.phone && (
            <div className="flex flex-col gap-2">
              <dt className="text-sm font-semibold">{t("phone")}</dt>
              <dd className="flex flex-wrap gap-3">
                <a
                  href={contact.phone.trim().startsWith("+") ? `tel:+${digits}` : `tel:${digits}`}
                  className="underline underline-offset-4"
                >
                  {contact.phone}
                </a>
                <a
                  href={`https://wa.me/${digits}`}
                  target="_blank"
                  rel="noreferrer"
                  className="underline underline-offset-4"
                >
                  {t("whatsapp")}
                </a>
              </dd>
            </div>
          )}
          {contact.address && (
            <div className="flex flex-col gap-2">
              <dt className="text-sm font-semibold">{t("address")}</dt>
              <dd>{contact.address}</dd>
            </div>
          )}
          {contact.hours && (
            <div className="flex flex-col gap-2">
              <dt className="text-sm font-semibold">{t("hours")}</dt>
              <dd>{contact.hours}</dd>
            </div>
          )}
        </dl>
      )}
    </div>
  )
}
