import { getMessages } from "next-intl/server"
import { notFound } from "next/navigation"
import { CheckoutDeliveryForm } from "../../../../../components/checkout-delivery-form"
import { loadDelivery, loadShop } from "../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export async function generateMetadata({ params }: Props) {
  const [shop, messages] = await Promise.all([loadShop((await params).slug), getMessages()])
  return { title: `${messages.vitrine.checkout.title} · ${shop?.name ?? ""}`, robots: { index: false } }
}

/** Écran Livraison : les zones viennent de la boutique, le reste du navigateur (panier, brouillon). */
export default async function CheckoutPage({ params }: Props) {
  const { slug } = await params
  const [shop, delivery, messages] = await Promise.all([loadShop(slug), loadDelivery(slug), getMessages()])
  if (!shop?.published || !delivery) notFound()
  return (
    <div className="mx-auto w-full max-w-7xl px-5 pt-8 md:px-10">
      <CheckoutDeliveryForm
        slug={slug}
        labels={messages.vitrine.checkout}
        buyer={messages.vitrine.buyer.checkout}
        delivery={delivery}
      />
    </div>
  )
}
