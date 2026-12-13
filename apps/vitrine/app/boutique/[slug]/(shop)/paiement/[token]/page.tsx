import type { Metadata } from "next"
import { getLocale, getMessages } from "next-intl/server"
import { notFound } from "next/navigation"
import { PaymentScreen } from "../../../../../../components/payment-screen"
import { PAYMENT_TOKEN } from "../../../../../../lib/payment"
import { loadDelivery, loadShop } from "../../../../../../lib/storefront"

type Props = { params: Promise<{ slug: string; token: string }> }

export async function generateMetadata(): Promise<Metadata> {
  const messages = await getMessages()
  return {
    title: messages.vitrine.checkout.online.pageTitle,
    // Ni indexée, ni suivie ; et l'adresse (qui contient le jeton) n'est pas transmise à la page de paiement.
    robots: { index: false, follow: false },
    referrer: "no-referrer",
  }
}

/** Page de paiement d'une commande, et page de retour de Wave : l'état vient toujours de Paiements. */
export default async function PaymentPage({ params }: Props) {
  const { slug, token } = await params
  if (!PAYMENT_TOKEN.test(token)) notFound()
  const [shop, delivery, messages, locale] = await Promise.all([
    loadShop(slug),
    loadDelivery(slug),
    getMessages(),
    getLocale(),
  ])
  if (!shop?.published) notFound()
  return (
    <div className="mx-auto w-full max-w-7xl px-5 pt-8 md:px-10">
      <PaymentScreen
        slug={slug}
        token={token}
        shopName={shop.name ?? ""}
        locale={locale}
        labels={messages.vitrine.checkout}
        cashOnDelivery={delivery?.cashOnDelivery ?? false}
      />
    </div>
  )
}
