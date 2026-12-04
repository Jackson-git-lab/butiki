import type { ReactNode } from "react"

import { products } from "../data"
import { AccountPage } from "./account"
import { CartPage } from "./cart"
import { CheckoutDeliveryPage, CheckoutPaymentPage } from "./checkout"
import { CollectionPage } from "./collection"
import { FavoritesPage } from "./favorites"
import { StoreHomePage } from "./home"
import { AboutPage, ComingSoonPage, ContactPage, PolicyPage, TrackingPage } from "./pages"
import { PaymentPage, type PayState } from "./payment"
import { StorefrontProductPage } from "./product"
import { ReportPage } from "./report"
import { ConditionsPage } from "./conditions"
import { StoreNotFoundPage, StoreUnavailablePage } from "./errors"

const PAY_STATES: PayState[] = ["redirection", "attente", "carte", "reussi", "echoue", "expire"]
const PAY_TITLES: Record<PayState, string> = {
  redirection: "Ouverture de Wave",
  attente: "Paiement en attente",
  carte: "Paiement par carte",
  reussi: "Commande confirmée",
  echoue: "Paiement refusé",
  expire: "Délai dépassé",
}

/** Adresses de la boutique côté client : #/boutique/… */
export function storefrontRoute(path: string, query: string, shopName: string): { title: string; page: ReactNode } {
  const params = new URLSearchParams(query)
  const rest = path.replace(/^\/boutique\/?/, "")
  const [section = "", id = ""] = rest.split("/")
  switch (section) {
    case "": {
      const cat = params.get("categorie")
      if (cat) return { title: cat, page: <CollectionPage key={cat} category={cat} query={params} /> }
      return { title: shopName, page: <StoreHomePage /> }
    }
    case "collection": {
      const cat = id ? decodeURIComponent(id) : null
      return { title: cat ?? "Tous les produits", page: <CollectionPage key={`${cat}?${query}`} category={cat} query={params} /> }
    }
    case "conditions":
      return { title: "Conditions de vente", page: <ConditionsPage /> }
    case "signaler":
      return { title: "Signaler cette boutique", page: <ReportPage /> }
    case "favoris":
      return { title: "Mes favoris", page: <FavoritesPage /> }
    case "compte":
      return { title: "Mon compte", page: <AccountPage back={params.get("retour")} /> }
    case "livraison-retours":
      return { title: "Livraison et retours", page: <PolicyPage /> }
    case "produit": {
      const p = products.find((x) => x.id === id)
      return { title: p?.name ?? "Produit introuvable", page: <StorefrontProductPage key={id} id={id} /> }
    }
    case "panier":
      return { title: "Panier", page: <CartPage /> }
    case "commande":
      return id === "paiement" ? { title: "Paiement", page: <CheckoutPaymentPage /> } : { title: "Livraison", page: <CheckoutDeliveryPage /> }
    case "paiement": {
      const st = (params.get("etat") ?? "attente") as PayState
      const state = PAY_STATES.includes(st) ? st : "attente"
      return { title: PAY_TITLES[state], page: <PaymentPage key={state} state={state} /> }
    }
    case "suivi":
      return { title: "Suivi de commande", page: <TrackingPage /> }
    case "bientot":
      return { title: "Ouvre bientôt", page: <ComingSoonPage /> }
    case "a-propos":
      return { title: "À propos", page: <AboutPage /> }
    case "contact":
      return { title: "Contact", page: <ContactPage /> }
    case "indisponible":
      return { title: "Momentanément indisponible", page: <StoreUnavailablePage /> }
    default:
      return { title: "Page introuvable", page: <StoreNotFoundPage /> }
  }
}
