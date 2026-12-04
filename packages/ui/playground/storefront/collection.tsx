import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { FilterHorizontalIcon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Sheet, SheetContent, SheetDescription, SheetTitle } from "../../src/components/ui/sheet"
import { Switch } from "../../src/components/ui/switch"
import { cn, formatFCFA } from "../../src/lib/utils"
import { categories, collectionHref, NB, StoreFrame, visibleProducts } from "./frame"
import { ProductCard, QuickView } from "./cards"
import { SWATCHES, type ExampleProduct } from "../data"
import { useProto } from "../store"

type Sort = "nouveautes" | "prix-croissant" | "prix-decroissant" | "promotions"
type PriceBand = "tous" | "petit" | "moyen" | "grand"

const SORTS: Record<Sort, string> = {
  nouveautes: "Nouveautés",
  "prix-croissant": "Prix croissant",
  "prix-decroissant": "Prix décroissant",
  promotions: "Promotions d’abord",
}
// Libellés recalculés à chaque affichage : la monnaie suit le pays choisi.
const BANDS: Record<PriceBand, { label: () => string; test: (p: number) => boolean }> = {
  tous: { label: () => "Tous les prix", test: () => true },
  petit: { label: () => `Moins de ${formatFCFA(5000)}`, test: (p) => p <= 5000 },
  moyen: { label: () => `De 5${NB}000 à ${formatFCFA(15000)}`, test: (p) => p > 5000 && p <= 15000 },
  grand: { label: () => `Plus de ${formatFCFA(15000)}`, test: (p) => p > 15000 },
}

const chip = (active: boolean) =>
  cn(
    "inline-flex min-h-10 items-center rounded-full px-4 text-sm transition-colors focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none",
    active ? "bg-foreground font-medium text-background" : "bg-card shadow-[inset_0_0_0_1px_var(--border)] hover:bg-accent",
  )

/** Liste de produits d'un rayon, avec tri et filtres. */
export function CollectionPage({ category, query }: { category: string | null; query: URLSearchParams }) {
  const [sort, setSort] = useState<Sort>((query.get("tri") as Sort) in SORTS ? (query.get("tri") as Sort) : "nouveautes")
  const [band, setBand] = useState<PriceBand>((query.get("prix") as PriceBand) in BANDS ? (query.get("prix") as PriceBand) : "tous")
  const [inStock, setInStock] = useState(false)
  const [onSale, setOnSale] = useState(query.get("tri") === "promotions")
  const [opts, setOpts] = useState<Record<string, string[]>>({})
  const [sheet, setSheet] = useState(false)
  const [quick, setQuick] = useState<ExampleProduct | null>(null)
  const { template } = useProto()

  const base = visibleProducts.filter((p) => !category || p.category === category)
  // Filtres par option, construits à partir des produits du rayon (Coloris, Taille…).
  const optionNames = [...new Set(base.flatMap((p) => p.options.map((o) => o.name)))]
  const optionValues = (n: string) => [...new Set(base.flatMap((p) => p.options.find((o) => o.name === n)?.values ?? []))]
  const toggleOpt = (n: string, v: string) => setOpts((o) => ({ ...o, [n]: o[n]?.includes(v) ? o[n]!.filter((x) => x !== v) : [...(o[n] ?? []), v] }))
  const matchOpts = (p: ExampleProduct) => Object.entries(opts).every(([n, vs]) => !vs.length || vs.some((v) => p.options.find((o) => o.name === n)?.values.includes(v)))
  const shown = base
    .filter((p) => BANDS[band].test(p.price) && (!inStock || p.stock > 0) && (!onSale || (p.compareAt ?? 0) > p.price) && matchOpts(p))
    .sort((a, b) => {
      if (sort === "prix-croissant") return a.price - b.price
      if (sort === "prix-decroissant") return b.price - a.price
      if (sort === "promotions") return Number(!!b.compareAt) - Number(!!a.compareAt) || a.addedDaysAgo - b.addedDaysAgo
      return a.addedDaysAgo - b.addedDaysAgo
    })
  const active = Number(band !== "tous") + Number(inStock) + Number(onSale) + Object.values(opts).reduce((n, v) => n + v.length, 0)
  const reset = () => {
    setBand("tous")
    setInStock(false)
    setOnSale(false)
    setOpts({})
  }

  const filters = (idp: string) => (
    <div className="flex flex-col gap-6">
      <fieldset className="flex flex-col gap-2.5">
        <legend className="mb-2.5 text-sm font-medium">Prix</legend>
        <div className="flex flex-wrap gap-2">
          {(Object.keys(BANDS) as PriceBand[]).map((k) => (
            <button key={k} type="button" aria-pressed={band === k} onClick={() => setBand(k)} className={chip(band === k)}>
              {BANDS[k].label()}
            </button>
          ))}
        </div>
      </fieldset>
      {optionNames.map((n) => (
        <fieldset key={n} className="flex flex-col gap-2.5">
          <legend className="mb-2.5 text-sm font-medium">{n}</legend>
          <div className="flex flex-wrap gap-2">
            {optionValues(n).map((v) => {
              const on = !!opts[n]?.includes(v)
              return (
                <button key={v} type="button" aria-pressed={on} onClick={() => toggleOpt(n, v)} className={cn(chip(on), "gap-2 px-3.5")}>
                  {n === "Coloris" && <span aria-hidden className="size-3.5 rounded-full shadow-[inset_0_0_0_1px_rgb(0_0_0/0.15)]" style={{ background: SWATCHES[v] ?? "#999" }} />}
                  {v}
                </button>
              )
            })}
          </div>
        </fieldset>
      ))}
      <div className="flex min-h-11 items-center justify-between gap-3">
        <label htmlFor={`${idp}-sale`} className="text-sm font-medium">En promotion</label>
        <Switch id={`${idp}-sale`} checked={onSale} onCheckedChange={setOnSale} />
      </div>
      <div className="flex min-h-11 items-center justify-between gap-3">
        <label htmlFor={`${idp}-stock`} className="text-sm font-medium">Disponibles uniquement</label>
        <Switch id={`${idp}-stock`} checked={inStock} onCheckedChange={setInStock} />
      </div>
    </div>
  )

  const sortSelect = (idp: string) => (
    <Select value={sort} onValueChange={(v) => setSort(v as Sort)}>
      <SelectTrigger id={`${idp}-sort`} className="h-10 w-full rounded-full bg-card md:w-52" aria-label="Trier par">
        <SelectValue />
      </SelectTrigger>
      <SelectContent align="end">
        {(Object.keys(SORTS) as Sort[]).map((k) => (
          <SelectItem key={k} value={k}>{SORTS[k]}</SelectItem>
        ))}
      </SelectContent>
    </Select>
  )

  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-7xl flex-col gap-6 px-5 pt-6 md:px-10 md:pt-10">
        <div className="flex flex-col gap-1">
          <nav aria-label="Fil d’Ariane" className="text-sm text-muted-foreground">
            <a href="#/boutique" className="inline-flex min-h-8 items-center hover:text-foreground">Accueil</a>
            <span aria-hidden> / </span>
            {category ? <a href={collectionHref()} className="inline-flex min-h-8 items-center hover:text-foreground">Tous les produits</a> : <span>Tous les produits</span>}
          </nav>
          <h1 className="sf-display text-[2.25rem] leading-tight md:text-[3rem]">{category ?? "Tous les produits"}</h1>
        </div>

        {/* Rayons */}
        <nav aria-label="Choisir un rayon" className="-mx-5 overflow-x-auto px-5 [scrollbar-width:none] md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden">
          <ul className="flex gap-2">
            {[null, ...categories].map((c) => (
              <li key={c ?? "tout"}>
                <a href={collectionHref(c)} aria-current={c === category ? "page" : undefined} className={cn(chip(c === category), "whitespace-nowrap")}>
                  {c ?? "Tout"}
                </a>
              </li>
            ))}
          </ul>
        </nav>

        {/* Barre de tri et filtres */}
        <div className="flex items-center justify-between gap-3 border-y border-border/60 py-3">
          <Button variant="outline" className="h-10 rounded-full bg-card md:hidden" onClick={() => setSheet(true)}>
            <HugeiconsIcon icon={FilterHorizontalIcon} strokeWidth={2} />
            Filtrer et trier{active > 0 && <span className="tabular"> ({active})</span>}
          </Button>
          <p aria-live="polite" className="text-sm text-muted-foreground tabular">
            {shown.length} produit{shown.length > 1 ? "s" : ""}
          </p>
          <div className="hidden items-center gap-2 md:flex">
            <label htmlFor="d-sort" className="text-sm text-muted-foreground">Trier par</label>
            {sortSelect("d")}
          </div>
        </div>

        <div className="grid grid-cols-[minmax(0,1fr)] gap-8 md:grid-cols-[220px_minmax(0,1fr)]">
          <aside aria-label="Filtres" className="hidden md:block">
            <div className="sticky top-24">{filters("d")}</div>
          </aside>
          {shown.length ? (
            <ul className="grid grid-cols-2 gap-x-3 gap-y-8 md:gap-x-5 lg:grid-cols-3">
              {shown.map((p) => (
                <li key={p.id}>
                  <ProductCard product={p} template={template} onQuickView={setQuick} />
                </li>
              ))}
            </ul>
          ) : (
            <div className="flex flex-col items-center gap-3 rounded-2xl bg-card px-6 py-14 text-center shadow-card">
              <p className="font-medium">Aucun produit avec ces filtres</p>
              <Button variant="outline" className="h-11 rounded-full px-5" onClick={reset}>Effacer les filtres</Button>
            </div>
          )}
        </div>
      </div>

      <QuickView product={quick} template={template} onClose={() => setQuick(null)} />
      <Sheet open={sheet} onOpenChange={setSheet}>
        <SheetContent side="bottom" showCloseButton={false} className="max-h-[85svh] gap-0 rounded-t-3xl">
          <div className="flex flex-col gap-1 px-5 pt-5 pb-2">
            <SheetTitle className="text-lg">Filtrer et trier</SheetTitle>
            <SheetDescription>{shown.length} produit{shown.length > 1 ? "s" : ""}</SheetDescription>
          </div>
          <div className="flex flex-col gap-6 overflow-y-auto px-5 py-4">
            <div className="flex flex-col gap-2.5">
              <label htmlFor="m-sort" className="text-sm font-medium">Trier par</label>
              {sortSelect("m")}
            </div>
            {filters("m")}
          </div>
          <div className="flex gap-2 border-t border-border/70 px-5 pt-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))]">
            <Button variant="ghost" className="h-12 flex-1 rounded-full" onClick={reset} disabled={!active}>Effacer</Button>
            <Button className="h-12 flex-[2] rounded-full text-base" onClick={() => setSheet(false)}>
              Voir {shown.length} produit{shown.length > 1 ? "s" : ""}
            </Button>
          </div>
        </SheetContent>
      </Sheet>
    </StoreFrame>
  )
}
