import type { Metadata } from "next"
import { NextIntlClientProvider } from "next-intl"
import { getLocale, getMessages, getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { BuyerAccount } from "../../../../../components/buyer-account"
import { ROOT_DOMAIN } from "../../../../../lib/host"
import { loadShop } from "../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.buyer")
  return { title: t("title"), robots: { index: false, follow: false }, referrer: "no-referrer" }
}

/**
 * {boutique}.butiki.ci/compte : les commandes et les adresses d'un acheteur connecté. La page ne lit aucun cookie, la
 * session n'est consultée que par les actions serveur.
 */
export default async function BuyerAccountPage({ params }: Props) {
  const { slug } = await params
  const [shop, t, locale, messages] = await Promise.all([
    loadShop(slug),
    getTranslations("vitrine.buyer"),
    getLocale(),
    getMessages(),
  ])
  if (!shop?.published) notFound()
  const { buyer, myData, tracking } = messages.vitrine
  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-6 px-5 pt-10">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t("title")}</h1>
      <NextIntlClientProvider
        messages={{ common: { secondFactor: messages.common.secondFactor }, vitrine: { buyer, myData, tracking } }}
      >
        <BuyerAccount
          slug={slug}
          country={shop.country ?? "CI"}
          shopPhone={shop.theme?.contact?.phone ?? null}
          // Le contact de Butiki est publié sur le site, avec la politique de confidentialité.
          privacyUrl={`https://${ROOT_DOMAIN}${locale === "en" ? "/en" : ""}/confidentialite/`}
        />
      </NextIntlClientProvider>
    </div>
  )
}
