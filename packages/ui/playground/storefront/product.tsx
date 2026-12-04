import { useEffect, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  ArrowDown01Icon,
  ArrowLeft01Icon,
  CheckmarkCircle02Icon,
  DeliveryTruck01Icon,
  MinusSignIcon,
  PlusSignIcon,
  RulerIcon,
  Share08Icon,
  ShoppingBag02Icon,
  Wallet01Icon,
  WhatsappIcon,
} from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { ProductGallery } from "../../src/components/product-gallery"
import { formatFCFA } from "../../src/lib/utils"
import { LOW_STOCK, products, shopExample } from "../data"
import { addToCart, markViewed, setProto, useProto } from "../store"
import { collectionHref, NB, StoreFrame, visibleProducts } from "./frame"
import { FavoriteButton, OptionPicker, ProductRail, QuickView, RecentlyViewed, SectionHead } from "./cards"
import { Dialog, DialogContent, DialogDescription, DialogTitle, DialogTrigger } from "../../src/components/ui/dialog"
import { cn } from "../../src/lib/utils"
import { useTaxLabel } from "./conditions"
import type { ExampleProduct } from "../data"
import { waHref } from "../../src/lib/countries"

/** Page produit vue par un client de la boutique : galerie, options, panier, détails. */
export function StorefrontProductPage({ id }: { id: string }) {
  const proto = useProto()
  const taxLabel = useTaxLabel()
  const product = products.find((p) => p.id === id)
  const [choice, setChoice] = useState<Record<string, string>>(() => Object.fromEntries((product?.options ?? []).map((o) => [o.name, o.values[0] ?? ""])))
  const [qty, setQty] = useState(1)
  const [quick, setQuick] = useState<ExampleProduct | null>(null)
  // Mémorise la fiche pour « Vus récemment » (sur cet appareil seulement), et remonte en haut.
  useEffect(() => {
    if (product && product.status === "actif") markViewed(product.id)
    window.scrollTo(0, 0)
    setChoice(Object.fromEntries((product?.options ?? []).map((o) => [o.name, o.values[0] ?? ""])))
    setQty(1)
  }, [id]) // eslint-disable-line react-hooks/exhaustive-deps

  if (!product) {
    return (
      <StoreFrame>
        <div className="mx-auto flex max-w-md flex-col items-center gap-3 py-24 text-center">
          <h1 className="text-2xl font-semibold tracking-tight">Ce produit n’existe pas</h1>
          <p className="text-muted-foreground">Il a peut-être été retiré de la boutique.</p>
          <Button asChild variant="outline">
            <a href="#/boutique">Voir tous les produits</a>
          </Button>
        </div>
      </StoreFrame>
    )
  }

  const soldOut = product.stock <= 0
  const few = !soldOut && product.stock <= LOW_STOCK
  const discount = product.compareAt && product.compareAt > product.price ? Math.round((1 - product.price / product.compareAt) * 100) : 0
  const methods = [proto.wave.connected && "Wave", proto.card.connected && "Carte Visa", proto.cod && "Paiement à la livraison"].filter(Boolean) as string[]

  const add = () => {
    // Le mini-panier s'ouvre sur le côté : le client voit ce qu'il a ajouté sans quitter la page.
    addToCart(product.id, choice, qty, product.stock)
    setQty(1)
  }
  const buyNow = () => {
    addToCart(product.id, choice, qty, product.stock)
    setProto({ cartOpen: false })
    window.location.hash = "/boutique/commande"
  }
  const share = async () => {
    const url = window.location.href
    try {
      if (navigator.share) await navigator.share({ title: product.name, url })
      else {
        await navigator.clipboard.writeText(url)
        toast.success("Lien copié", { description: "Collez-le dans WhatsApp pour l’envoyer." })
      }
    } catch {
      /* partage annulé par le client */
    }
  }
  const related = [
    ...visibleProducts.filter((p) => p.category === product.category && p.id !== product.id),
    ...visibleProducts.filter((p) => p.category !== product.category),
  ].slice(0, 8)
  const t = proto.template
  const btn = "sf-btn-r h-12 text-base"

  return (
    <StoreFrame>
      <div className="mx-auto w-full max-w-7xl px-5 pt-4 pb-32 md:px-10 md:pt-8 md:pb-16">
        <nav aria-label="Fil d’Ariane" className="mb-4 flex items-center gap-1 text-sm text-muted-foreground">
          <a href="#/boutique" className="inline-flex min-h-11 items-center gap-1 rounded-lg pr-1 hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none md:min-h-8">
            <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" />
            Boutique
          </a>
          <span aria-hidden>/</span>
          <a href={collectionHref(product.category)} className="inline-flex min-h-11 items-center rounded-lg px-1 hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none md:min-h-8">
            {product.category}
          </a>
        </nav>
        {product.status === "brouillon" && (
          <p role="note" className="mb-4 rounded-xl bg-warning-soft px-4 py-3 text-sm text-warning">
            <span className="font-medium">Brouillon.</span> Vos clients ne voient pas encore ce produit{NB}: passez-le «{NB}En vente{NB}» pour le publier.
          </p>
        )}

        <div className="grid grid-cols-[minmax(0,1fr)] gap-6 md:grid-cols-[minmax(0,1.15fr)_minmax(0,1fr)] md:gap-10">
          <ProductGallery images={product.images} className="md:sticky md:top-20 md:self-start" />

          <div className="flex min-w-0 flex-col gap-6">
            <div className="flex flex-col gap-2">
              <div className="flex items-start justify-between gap-3">
                <h1 className={cn("sf-display text-balance", t === "mode" ? "text-[2.25rem] leading-[1.05] md:text-[3rem]" : "text-[1.75rem] leading-tight md:text-[2.25rem]")}>{product.name}</h1>
                <FavoriteButton product={product} size="lg" className="mt-1 shrink-0 bg-muted text-foreground shadow-none hover:bg-accent" />
              </div>
              <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1 tabular">
                <span className="text-xl font-semibold">{formatFCFA(product.price)}</span>
                {discount > 0 && (
                  <>
                    <s className="text-muted-foreground">
                      <span className="sr-only">Prix avant réduction{NB}: </span>
                      {formatFCFA(product.compareAt!)}
                    </s>
                    <span className="rounded-full bg-success-soft px-2 py-0.5 text-xs font-medium text-success">−{discount}{NB}%</span>
                  </>
                )}
              </div>
              <p className="text-xs text-muted-foreground">
                {taxLabel}, livraison en plus. <a href="#/boutique/conditions" className="underline underline-offset-2">Conditions de vente</a>
              </p>
              <StockLine soldOut={soldOut} few={few} stock={product.stock} />
            </div>

            {product.options.map((o) => (
              <div key={o.name} className="flex flex-col gap-1">
                <OptionPicker name={o.name} values={o.values} value={choice[o.name] ?? ""} onChange={(v) => setChoice((c) => ({ ...c, [o.name]: v }))} idPrefix={`p-${product.id}`} />
                {o.name === "Taille" && <SizeGuide />}
              </div>
            ))}

            {!soldOut && (
              <div className="flex flex-col gap-2.5">
                <span id="qty-label" className="text-sm font-medium">Quantité</span>
                <div role="group" aria-labelledby="qty-label" className="sf-btn-r inline-flex h-11 items-center self-start bg-card shadow-[inset_0_0_0_1px_var(--border)]">
                  <button
                    type="button"
                    onClick={() => setQty((q) => Math.max(1, q - 1))}
                    disabled={qty <= 1}
                    aria-label="Retirer un"
                    className="grid size-11 place-items-center rounded-full text-foreground hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:text-muted-foreground/50 disabled:hover:bg-transparent"
                  >
                    <HugeiconsIcon icon={MinusSignIcon} strokeWidth={2} className="size-4" />
                  </button>
                  <output aria-live="polite" className="w-8 text-center font-medium tabular">{qty}</output>
                  <button
                    type="button"
                    onClick={() => setQty((q) => Math.min(product.stock, q + 1))}
                    disabled={qty >= product.stock}
                    aria-label="Ajouter un"
                    className="grid size-11 place-items-center rounded-full text-foreground hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:text-muted-foreground/50 disabled:hover:bg-transparent"
                  >
                    <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} className="size-4" />
                  </button>
                </div>
              </div>
            )}

            {/* Ordinateur : boutons dans le flux. Mobile : barre collée en bas (plus bas). */}
            {soldOut ? (
              <Button asChild size="lg" variant="outline" className={btn}>
                <a href={waHref(shopExample.phone)} target="_blank" rel="noreferrer">
                  <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                  Demander le retour en stock
                </a>
              </Button>
            ) : (
              <div className="hidden flex-col gap-2 md:flex">
                <Button size="lg" className={cn(btn, "transition-transform active:scale-[0.98]")} onClick={add}>
                  <HugeiconsIcon icon={ShoppingBag02Icon} strokeWidth={2} />
                  Ajouter au panier
                </Button>
                <Button size="lg" variant="outline" className={cn(btn, "bg-card")} onClick={buyNow}>
                  Acheter maintenant
                </Button>
              </div>
            )}

            {product.description && (
              <section aria-labelledby="desc-title" className="flex flex-col gap-2">
                <h2 id="desc-title" className="text-base font-semibold">Description</h2>
                <p className="leading-relaxed text-pretty text-foreground/85">{product.description}</p>
              </section>
            )}

            <div className="flex flex-col border-t border-border/70">
              {product.details.length > 0 && (
                <Disclosure title="Caractéristiques" open>
                  <dl className="flex flex-col">
                    {product.details.map((d) => (
                      <div key={d.label} className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)] gap-3 border-b border-border/50 py-2.5 text-sm last:border-0">
                        <dt className="text-muted-foreground">{d.label}</dt>
                        <dd>{d.value}</dd>
                      </div>
                    ))}
                  </dl>
                </Disclosure>
              )}
              <Disclosure title="Livraison et retours" icon={DeliveryTruck01Icon}>
                <ul className="flex list-disc flex-col gap-1.5 pl-5 text-sm text-muted-foreground">
                  <li>Livraison à {shopExample.city} en 24 à 48{NB}h, dès {formatFCFA(Math.min(...proto.zones.map((z) => z.fee)))} selon la commune.{Number.isFinite(proto.freeFrom) && <> Offerte dès {formatFCFA(proto.freeFrom)} d’achats.</>}</li>
                  {proto.pickup && <li>Retrait gratuit à la boutique, {shopExample.address}.</li>}
                  <li>Échange possible sous 7{NB}jours si la taille ne convient pas.</li>
                </ul>
                <a href="#/boutique/livraison-retours" className="mt-1 inline-flex min-h-11 items-center text-sm font-medium text-primary-ink underline-offset-2 hover:underline">Conditions complètes</a>
              </Disclosure>
              <Disclosure title="Paiement" icon={Wallet01Icon}>
                <p className="text-sm text-muted-foreground">
                  {methods.length
                    ? `${methods.join(", ")}. Le paiement va directement à la boutique.`
                    : `Aucun moyen de paiement n’est encore connecté. Utilisez «${NB}Simuler${NB}» en haut de la page pour en connecter un.`}
                </p>
              </Disclosure>
            </div>

            <button
              type="button"
              onClick={share}
              className="inline-flex min-h-11 items-center gap-2 self-start rounded-full text-sm font-medium text-muted-foreground hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
            >
              <HugeiconsIcon icon={Share08Icon} strokeWidth={2} className="size-4" />
              Partager ce produit
            </button>
          </div>
        </div>

        {related.length > 0 && (
          <section aria-labelledby="related" className="mt-20 flex flex-col gap-6">
            <SectionHead id="related" title="Vous aimerez aussi" href={collectionHref(product.category)} link={`Tout le rayon ${product.category}`} template={t} />
            <ProductRail items={related} template={t} onQuickView={setQuick} label="Produits similaires" />
          </section>
        )}
        <div className="mt-20">
          <RecentlyViewed template={t} onQuickView={setQuick} exclude={product.id} />
        </div>
      </div>
      <QuickView product={quick} template={t} onClose={() => setQuick(null)} />

      {/* Barre d'achat mobile */}
      <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border/60 bg-background/85 px-4 pt-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))] backdrop-blur-xl md:hidden">
        <div className="flex items-center gap-3">
          <div className="flex min-w-0 flex-col">
            <span className="truncate text-xs text-muted-foreground">{product.name}</span>
            <span className="font-semibold tabular">{formatFCFA(product.price * (soldOut ? 1 : qty))}</span>
          </div>
          <Button size="lg" className={cn(btn, "ml-auto flex-1")} disabled={soldOut} onClick={add}>
            {soldOut ? "Épuisé" : "Ajouter au panier"}
          </Button>
        </div>
      </div>
    </StoreFrame>
  )
}

function StockLine({ soldOut, few, stock }: { soldOut: boolean; few: boolean; stock: number }) {
  if (soldOut) return <p className="text-sm font-medium text-danger">Épuisé pour le moment</p>
  if (few)
    return (
      <p className="flex items-center gap-1.5 text-sm font-medium text-warning">
        <span aria-hidden className="size-1.5 rounded-full bg-warning" />
        Plus que {stock} en stock
      </p>
    )
  return (
    <p className="flex items-center gap-1.5 text-sm text-success">
      <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4" />
      En stock
    </p>
  )
}

/** Bloc dépliable, natif (léger, accessible au clavier et au lecteur d'écran). */
function Disclosure({ title, icon, open, children }: { title: string; icon?: typeof Wallet01Icon; open?: boolean; children: React.ReactNode }) {
  return (
    <details open={open} className="group border-b border-border/70">
      <summary className="flex min-h-14 cursor-pointer list-none items-center gap-3 font-medium focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none [&::-webkit-details-marker]:hidden">
        {icon && <HugeiconsIcon icon={icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />}
        <span className="flex-1">{title}</span>
        <HugeiconsIcon icon={ArrowDown01Icon} strokeWidth={2} className="size-4 text-muted-foreground transition-transform duration-200 group-open:rotate-180" />
      </summary>
      <div className="pb-4">{children}</div>
    </details>
  )
}


/** Guide des tailles de la boutique (mesures du corps, en centimètres). */
const SIZES = [
  ["S", "84–88", "66–70", "90–94"],
  ["M", "88–94", "70–76", "94–100"],
  ["L", "94–100", "76–82", "100–106"],
  ["XL", "100–108", "82–90", "106–114"],
]
function SizeGuide() {
  return (
    <Dialog>
      <DialogTrigger className="inline-flex min-h-11 items-center gap-1.5 self-start text-sm font-medium underline underline-offset-4">
        <HugeiconsIcon icon={RulerIcon} strokeWidth={1.8} className="size-4" />
        Guide des tailles
      </DialogTrigger>
      <DialogContent className="sm:max-w-lg">
        <DialogTitle>Guide des tailles</DialogTitle>
        <DialogDescription>Mesurez-vous près du corps, sans serrer. Entre deux tailles, prenez la plus grande.</DialogDescription>
        <div className="overflow-x-auto">
          <table className="w-full text-sm tabular">
            <caption className="sr-only">Mesures du corps en centimètres pour chaque taille</caption>
            <thead>
              <tr className="border-b border-border text-left text-muted-foreground">
                <th scope="col" className="py-2 pr-3 font-medium">Taille</th>
                <th scope="col" className="py-2 pr-3 font-medium">Tour de poitrine</th>
                <th scope="col" className="py-2 pr-3 font-medium">Tour de taille</th>
                <th scope="col" className="py-2 font-medium">Tour de hanches</th>
              </tr>
            </thead>
            <tbody>
              {SIZES.map(([s, ...v]) => (
                <tr key={s} className="border-b border-border/50 last:border-0">
                  <th scope="row" className="py-2.5 pr-3 text-left font-semibold">{s}</th>
                  {v.map((x, i) => (
                    <td key={i} className="py-2.5 pr-3">{x}{NB}cm</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <p className="text-sm text-muted-foreground">Un doute{"\u202f"}? Écrivez-nous sur WhatsApp avec vos mesures, nous vous conseillons.</p>
      </DialogContent>
    </Dialog>
  )
}
