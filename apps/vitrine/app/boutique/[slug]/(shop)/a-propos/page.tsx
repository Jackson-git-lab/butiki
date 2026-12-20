import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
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
  return pageMetadata(shop, "/a-propos", { title: `${t("about")} · ${shop.name ?? ""}` })
}

/** Page « À propos » : le texte saisi par le commerçant dans Apparence. */
export default async function AboutPage({ params }: Props) {
  const [shop, t] = await Promise.all([loadShop((await params).slug), getTranslations("vitrine.shop")])
  if (!shop?.published || !shop.theme?.about) notFound()
  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-6 px-5 pt-10">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t("about")}</h1>
      <p className="text-lg leading-relaxed whitespace-pre-line text-pretty">{shop.theme.about}</p>
    </div>
  )
}
