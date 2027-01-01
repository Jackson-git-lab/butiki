import type { Metadata, Viewport } from "next"
import { getLocale, getMessages } from "next-intl/server"
import { notFound } from "next/navigation"
import type { ReactNode } from "react"
import { CartProvider } from "../../../../components/cart-provider"
import { ComingSoon } from "../../../../components/coming-soon"
import { ShopFrame } from "../../../../components/shop-frame"
import { ShopUnavailable } from "../../../../components/shop-states"
import { PwaClient } from "../../../../components/pwa-client"
import { shopMarket } from "../../../../lib/market"
import { safeColor } from "../../../../lib/pwa"
import { pageMetadata } from "../../../../lib/seo"
import { loadAds, loadShop } from "../../../../lib/storefront"

type Params = { params: Promise<{ slug: string }> }

export async function generateMetadata({ params }: Params): Promise<Metadata> {
  const shop = await loadShop((await params).slug)
  if (!shop) return {}
  // Valeurs par défaut de toutes les pages ; chacune donne son adresse canonique. Une boutique pas encore ouverte,
  // suspendue ou fermée n'apparaît pas dans les moteurs de recherche.
  return {
    ...pageMetadata(shop, ""),
    alternates: undefined,
    // Chaque boutique s'installe sous son nom, sa couleur et son icône (voir lib/pwa.ts).
    manifest: "/manifest",
    icons: { apple: "/icone/180" },
    appleWebApp: { capable: true, title: shop.name, statusBarStyle: "default" },
  }
}

export async function generateViewport({ params }: Params): Promise<Viewport> {
  const shop = await loadShop((await params).slug)
  return { themeColor: safeColor(shop?.theme?.primaryColor) }
}

/** Cadre commun des pages d'une boutique ; la boutique vient du sous-domaine (voir proxy.ts). */
export default async function ShopLayout({ params, children }: Params & { children: ReactNode }) {
  const shop = await loadShop((await params).slug)
  if (!shop) notFound()
  if (shop.status === "SUSPENDED" || shop.status === "CLOSED") return <ShopUnavailable name={shop.name ?? ""} />
  if (!shop.published) return <ComingSoon name={shop.name ?? ""} />
  const [locale, messages, ads] = await Promise.all([getLocale(), getMessages(), loadAds((await params).slug)])
  const labels = { cart: messages.vitrine.cart, product: messages.vitrine.product }
  return (
    <CartProvider slug={shop.slug ?? ""} locale={locale} labels={labels} {...shopMarket(shop)}>
      <ShopFrame shop={shop} ticker={ads.ticker}>
        {children}
      </ShopFrame>
      <PwaClient
        enabled={process.env.NODE_ENV === "production"}
        install={{
          region: messages.common.pwa.install.region,
          title: messages.common.pwa.install.title,
          description: messages.common.pwa.install.description,
          install: messages.common.pwa.install.action,
          dismiss: messages.common.pwa.install.dismiss,
          iosTitle: messages.common.pwa.install.iosTitle,
          iosSteps: messages.common.pwa.install.iosSteps,
        }}
        update={messages.common.pwa.update}
      />
    </CartProvider>
  )
}
