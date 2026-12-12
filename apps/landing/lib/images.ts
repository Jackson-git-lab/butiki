// Photos d'exemple de la maquette, reprises telles quelles (crédits dans les mentions légales).
import type { StaticImageData } from "next/image"
import braceletPhoto from "../../../packages/ui/playground/public/exemples/bracelet-1.webp"
import candle from "../../../packages/ui/playground/public/exemples/bougie-1.webp"
import basket from "../../../packages/ui/playground/public/exemples/panier-1.webp"
import coffee from "../../../packages/ui/playground/public/exemples/cafe-1.webp"
import bissap from "../../../packages/ui/playground/public/exemples/bissap-1.webp"
import necklace from "../../../packages/ui/playground/public/exemples/collier-1.webp"
import cushion from "../../../packages/ui/playground/public/exemples/coussin-1.webp"
import cover from "../../../packages/ui/playground/public/exemples/fond-accueil.webp"
import heroFashion from "../../../packages/ui/playground/public/exemples/hero-elegance-1.webp"
import heroGeneral from "../../../packages/ui/playground/public/exemples/hero-galerie-1.webp"
import heroAds from "../../../packages/ui/playground/public/exemples/hero-galerie-2.webp"
import heroGrocery from "../../../packages/ui/playground/public/exemples/hero-marche-1.webp"
import shea from "../../../packages/ui/playground/public/exemples/karite-1.webp"
import honey from "../../../packages/ui/playground/public/exemples/miel-1.webp"
import dress from "../../../packages/ui/playground/public/exemples/robe-1.webp"
import bag from "../../../packages/ui/playground/public/exemples/sac-1.webp"
import soap from "../../../packages/ui/playground/public/exemples/savon-1.webp"

const url = (image: StaticImageData | string) => (typeof image === "string" ? image : image.src)

export const photos = {
  cover: url(cover),
  heroFashion: url(heroFashion),
  heroGrocery: url(heroGrocery),
  heroGeneral: url(heroGeneral),
  heroAds: url(heroAds),
}

export const products = {
  bag: { image: url(bag), price: 15000 },
  dress: { image: url(dress), price: 22000 },
  shea: { image: url(shea), price: 8000 },
  necklace: { image: url(necklace), price: 4000 },
  candle: { image: url(candle), price: 7000 },
  coffee: { image: url(coffee), price: 3000 },
  bissap: { image: url(bissap), price: 2500 },
  soap: { image: url(soap), price: 2000 },
  basket: { image: url(basket), price: 9000 },
  cushion: { image: url(cushion), price: 12000 },
  honey: { image: url(honey), price: 6000 },
  bracelet: { image: url(braceletPhoto), price: 2500 },
}
export type ProductKey = keyof typeof products
