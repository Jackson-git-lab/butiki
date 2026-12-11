import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { CartView } from "../../../../../components/cart-view"
import { loadShop } from "../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export async function generateMetadata({ params }: Props) {
  const [shop, t] = await Promise.all([loadShop((await params).slug), getTranslations("vitrine.cart")])
  return { title: `${t("title")} · ${shop?.name ?? ""}`, robots: { index: false } }
}

/** Le contenu vient du navigateur : la page elle-même est identique pour tous. */
export default async function CartPage({ params }: Props) {
  const [shop, t] = await Promise.all([loadShop((await params).slug), getTranslations("vitrine.cart")])
  if (!shop?.published) notFound()
  const phone = shop.theme?.contact?.phone?.replace(/[^\d]/g, "")
  return (
    <div className="mx-auto flex w-full max-w-7xl flex-col gap-6 px-5 pt-8 md:px-10">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t("title")}</h1>
      <CartView whatsapp={phone || undefined} />
    </div>
  )
}
