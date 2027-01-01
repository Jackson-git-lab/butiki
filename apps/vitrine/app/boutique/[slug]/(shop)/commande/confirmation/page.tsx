import { getMessages } from "next-intl/server"
import { notFound } from "next/navigation"
import { OrderConfirmation } from "../../../../../../components/order-confirmation"
import { shopMarket } from "../../../../../../lib/market"
import { loadShop } from "../../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export async function generateMetadata({ params }: Props) {
  const [shop, messages] = await Promise.all([loadShop((await params).slug), getMessages()])
  return { title: `${messages.vitrine.checkout.confirmation.title} · ${shop?.name ?? ""}`, robots: { index: false } }
}

/** Accusé de réception : le contenu vient de la réponse de Commerce, gardée par le navigateur. */
export default async function OrderConfirmationPage({ params }: Props) {
  const { slug } = await params
  const shop = await loadShop(slug)
  if (!shop?.published) notFound()
  const messages = await getMessages()
  return (
    <div className="mx-auto w-full max-w-7xl px-5 pt-8 md:px-10">
      <OrderConfirmation
        slug={slug}
        country={shopMarket(shop).country}
        labels={messages.vitrine.checkout}
        buyer={messages.vitrine.buyer.offer}
      />
    </div>
  )
}
