import type { Metadata } from "next"
import { NextIntlClientProvider } from "next-intl"
import { getLocale, getMessages, getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { MyData } from "../../../../../components/my-data"
import { ROOT_DOMAIN } from "../../../../../lib/host"
import { callApi, hasSession } from "../../../../../lib/my-data"
import { loadShop } from "../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export const dynamic = "force-dynamic"

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.myData")
  return { title: t("title"), robots: { index: false, follow: false }, referrer: "no-referrer" }
}

/** {boutique}.butiki.ci/mes-donnees : un acheteur télécharge ou supprime les données de son compte. */
export default async function MyDataPage({ params }: Props) {
  const [shop, t, locale, messages] = await Promise.all([
    loadShop((await params).slug),
    getTranslations("vitrine.myData"),
    getLocale(),
    getMessages(),
  ])
  if (!shop?.published) notFound()
  const [methods, me] = await Promise.all([
    callApi<{ phone?: boolean }>("/auth/methods"),
    hasSession().then((open) => (open ? callApi<{ mfaRequired?: boolean }>("/me") : null)),
  ])
  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-6 px-5 pt-10">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t("title")}</h1>
      <p className="text-muted-foreground">{t("intro")}</p>
      <NextIntlClientProvider
        messages={{
          common: { secondFactor: messages.common.secondFactor, accountDeletion: messages.common.accountDeletion },
          vitrine: { myData: messages.vitrine.myData },
        }}
      >
        <MyData
          initialStep={me?.ok ? (me.data.mfaRequired ? "factor" : "account") : "identify"}
          phoneOpen={!methods.ok || methods.data.phone !== false}
          country={shop.country ?? "CI"}
          shopPhone={shop.theme?.contact?.phone ?? null}
          // Le contact de Butiki est publié sur le site, avec la politique de confidentialité.
          privacyUrl={`https://${ROOT_DOMAIN}${locale === "en" ? "/en" : ""}/confidentialite/`}
        />
      </NextIntlClientProvider>
    </div>
  )
}
