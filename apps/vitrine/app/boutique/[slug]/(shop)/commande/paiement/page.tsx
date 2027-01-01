import { getMessages } from "next-intl/server"
import { notFound } from "next/navigation"
import { CheckoutPayment } from "../../../../../../components/checkout-payment"
import { loadDelivery, loadShop } from "../../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string }> }

export async function generateMetadata({ params }: Props) {
  const [shop, messages] = await Promise.all([loadShop((await params).slug), getMessages()])
  return { title: `${messages.vitrine.checkout.payment.title} · ${shop?.name ?? ""}`, robots: { index: false } }
}

/** Écran Paiement : seuls les moyens que la boutique propose sont affichés. */
export default async function CheckoutPaymentPage({ params }: Props) {
  const { slug } = await params
  const [shop, delivery, messages] = await Promise.all([loadShop(slug), loadDelivery(slug), getMessages()])
  if (!shop?.published || !delivery) notFound()
  return (
    <div className="mx-auto w-full max-w-7xl px-5 pt-8 md:px-10">
      <CheckoutPayment
        slug={slug}
        shopName={shop.name ?? ""}
        labels={messages.vitrine.checkout}
        paymentMethods={delivery.paymentMethods ?? []}
        pickupPoints={delivery.pickupPoints ?? []}
      />
    </div>
  )
}
