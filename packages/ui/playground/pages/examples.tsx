import { HugeiconsIcon } from "@hugeicons/react"
import { CheckmarkCircle02Icon } from "@hugeicons/core-free-icons"

import { cn } from "../../src/lib/utils"
import type { TemplateId } from "../data"
import { setProto } from "../store"
import { Appear, Browser, Phone, StoreScreen } from "./landing-parts"
import { SitePage } from "./site-pages"

const NB = " "

const EXAMPLES: Array<{ id: TemplateId; name: string; for: string; text: string; points: string[] }> = [
  {
    id: "mode",
    name: "Élégance",
    for: "Mode, beauté, bijoux",
    text: "Une bannière plein écran, des titres de magazine et des photos en portrait. L’en-tête devient transparent sur la bannière.",
    points: ["Cartes produit en portrait, deuxième photo au survol", "Guide des tailles et coloris en vraies couleurs", "Pied de page sombre, inscription aux nouveautés"],
  },
  {
    id: "alimentation",
    name: "Marché",
    for: "Alimentation, épicerie",
    text: "La recherche en avant, le panier avec son montant toujours visible, et l’ajout en un geste depuis la liste.",
    points: ["Ajout au panier puis quantité en un toucher", "Rayons en pastilles, vente flash en avant", "Ville de livraison affichée dans l’en-tête"],
  },
  {
    id: "general",
    name: "Galerie",
    for: "Maison, artisanat, tout produit",
    text: "Un grand panneau de bannières, les rayons en mosaïque et des onglets pour vos nouveautés et vos promotions.",
    points: ["Menu « Boutique » avec rayons et promotions", "Mosaïque des rayons en images", "Bloc histoire pour présenter l’atelier"],
  },
]

/** Boutiques de démonstration, marquées « Exemple » (architecture des interfaces, § 1). */
export function ExamplesPage() {
  return (
    <SitePage>
      <section aria-labelledby="ex-title" className="mx-auto flex max-w-6xl flex-col gap-5 px-4 pt-16 pb-10 md:px-8 md:pt-24">
        <h1 id="ex-title" className="hero-title max-w-3xl text-[2.75rem] leading-[1] font-semibold tracking-[-0.045em] text-balance md:text-[4.5rem]">
          Trois boutiques d’exemple, à visiter
        </h1>
        <p className="hero-sub max-w-2xl text-lg text-pretty text-foreground/75 md:text-xl">
          Chaque modèle avec ses produits, ses bannières et son parcours d’achat complet. Ce sont des démonstrations{NB}: rien n’y est vraiment vendu.
        </p>
      </section>
      <ul className="mx-auto flex max-w-6xl flex-col gap-6 px-4 pb-20 md:px-8 md:pb-28">
        {EXAMPLES.map((e, i) => (
          <Appear as="li" key={e.id} className={cn("grid items-center gap-8 overflow-hidden rounded-[2rem] bg-card p-6 shadow-card md:grid-cols-[minmax(0,1.3fr)_minmax(0,1fr)] md:gap-12 md:p-10", i % 2 === 1 && "md:[&>div:first-child]:order-2")}>
            <div className="relative pb-10" aria-hidden>
              <Browser url="exemple.butiki.ci" className="w-[88%]">
                <StoreScreen template={e.id} />
              </Browser>
              <div className="absolute right-0 bottom-0 w-[32%] max-w-[180px]">
                <Phone>
                  <StoreScreen template={e.id} compact />
                </Phone>
              </div>
            </div>
            <div className="flex flex-col gap-4">
              <span className="inline-flex self-start rounded-full bg-muted px-3 py-1 text-xs font-semibold">Exemple</span>
              <h2 className="text-[2rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[2.5rem]">{e.name}</h2>
              <p className="text-sm font-medium text-muted-foreground">{e.for}</p>
              <p className="text-lg text-pretty">{e.text}</p>
              <ul className="flex flex-col gap-2 text-muted-foreground">
                {e.points.map((p) => (
                  <li key={p} className="flex items-start gap-2">
                    <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-primary-ink" />
                    {p}
                  </li>
                ))}
              </ul>
              <div className="mt-2 flex flex-wrap gap-2">
                <a
                  href="#/boutique"
                  onClick={() => setProto({ template: e.id })}
                  className="inline-flex h-12 items-center rounded-full bg-primary px-6 font-semibold text-primary-foreground transition-transform active:scale-[0.98] focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
                >
                  Visiter l’exemple {e.name}
                </a>
                <a href="#/bienvenue" className="inline-flex h-12 items-center rounded-full px-5 font-semibold hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
                  Créer ma boutique
                </a>
              </div>
            </div>
          </Appear>
        ))}
      </ul>
    </SitePage>
  )
}
