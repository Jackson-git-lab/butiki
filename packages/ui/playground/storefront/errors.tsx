import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Search01Icon, WifiDisconnected01Icon, Wrench01Icon } from "@hugeicons/core-free-icons"

import { products } from "../data"
import { useProto } from "../store"
import { collectionHref, StoreFrame, visibleProducts } from "./frame"
import { ProductRail, QuickView } from "./cards"
import type { ExampleProduct } from "../data"

/** Page introuvable de la boutique : on garde le client dans la boutique, avec une recherche et des idées. */
export function StoreNotFoundPage() {
  const { template } = useProto()
  const [q, setQ] = useState("")
  const [quick, setQuick] = useState<ExampleProduct | null>(null)
  const picks = visibleProducts.filter((p) => p.stock > 0).slice(0, 8)
  return (
    <StoreFrame>
      <section aria-labelledby="nf" className="mx-auto flex w-full max-w-2xl flex-col items-center gap-5 px-5 pt-16 pb-10 text-center md:pt-24">
        {/* Chiffre décoratif en pseudo-élément : ignoré par les lecteurs d'écran et le contrôle de contraste. */}
        <div aria-hidden className="sf-display text-[5rem] leading-none text-foreground/15 before:content-['404'] md:text-[7rem]" />
        <h1 id="nf" className="sf-display text-[2rem] leading-tight md:text-[2.75rem]">Cette page n’existe plus</h1>
        <p className="max-w-md text-pretty text-muted-foreground">Le produit a peut-être été retiré, ou le lien est incomplet. Cherchez ce qui vous plaisait{" "}:</p>
        <form
          role="search"
          className="flex w-full max-w-md"
          onSubmit={(e) => {
            e.preventDefault()
            window.location.hash = `/boutique/collection${q.trim() ? `?q=${encodeURIComponent(q.trim())}` : ""}`
          }}
        >
          <label htmlFor="nf-q" className="sr-only">Rechercher dans la boutique</label>
          <div className="sf-btn-r flex h-12 w-full items-center gap-2 bg-card pl-4 shadow-[inset_0_0_0_1px_var(--border)]">
            <HugeiconsIcon icon={Search01Icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
            <input id="nf-q" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Sac, robe, karité…" className="h-full min-w-0 flex-1 bg-transparent text-base outline-none" />
            <button type="submit" className="sf-btn-r m-1 h-10 bg-foreground px-4 text-sm font-semibold text-background">Rechercher</button>
          </div>
        </form>
        <a href={collectionHref()} className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">Voir tous les produits</a>
      </section>
      <div className="mx-auto w-full max-w-7xl px-5 md:px-10">
        <h2 className="sf-display mb-5 text-2xl">Nos idées du moment</h2>
        <ProductRail items={picks.length ? picks : products.slice(0, 4)} template={template} onQuickView={setQuick} label="Idées du moment" />
      </div>
      <QuickView product={quick} template={template} onClose={() => setQuick(null)} />
    </StoreFrame>
  )
}

/** Boutique momentanément indisponible (maintenance ou boutique en pause) : honnête et utile. */
export function StoreUnavailablePage() {
  const { shopName } = useProto()
  return (
    <main className="sf flex min-h-svh flex-col items-center justify-center gap-5 bg-background px-6 text-center" data-template={useProto().template}>
      <span className="grid size-16 place-items-center rounded-full bg-muted">
        <HugeiconsIcon icon={Wrench01Icon} strokeWidth={1.7} className="size-8" />
      </span>
      <h1 className="sf-display text-[2rem] leading-tight">{shopName} revient très vite</h1>
      <p className="max-w-sm text-pretty text-muted-foreground">La boutique est momentanément indisponible. Vos commandes en cours ne sont pas touchées et vos paiements sont en sécurité.</p>
      <button type="button" onClick={() => window.location.reload()} className="sf-btn-r h-12 bg-foreground px-6 font-semibold text-background">Réessayer</button>
    </main>
  )
}

/** Écran « hors connexion » (application installée, sans réseau). */
export function OfflinePage({ store = false }: { store?: boolean }) {
  return (
    <main className="flex min-h-svh flex-col items-center justify-center gap-5 bg-background px-6 text-center">
      <span className="grid size-16 place-items-center rounded-full bg-warning-soft text-warning">
        <HugeiconsIcon icon={WifiDisconnected01Icon} strokeWidth={1.8} className="size-8" />
      </span>
      <h1 className="font-display text-[1.75rem] leading-tight font-semibold tracking-[-0.025em]">Pas de connexion</h1>
      <p className="max-w-sm text-pretty text-muted-foreground">
        {store
          ? "Les pages que vous avez déjà vues restent consultables. Il faudra la connexion pour commander."
          : "Vos commandes et produits déjà chargés restent consultables. Ce que vous modifiez maintenant sera envoyé dès le retour du réseau."}
      </p>
      <button type="button" onClick={() => window.location.reload()} className="h-12 rounded-full bg-primary px-6 font-semibold text-primary-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
        Réessayer
      </button>
    </main>
  )
}
