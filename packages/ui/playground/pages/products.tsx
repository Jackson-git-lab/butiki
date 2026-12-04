import { HugeiconsIcon } from "@hugeicons/react"
import { useState } from "react"
import { Alert02Icon, ArrowRight01Icon, FileImportIcon, PlusSignIcon, Search01Icon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { ToggleGroup, ToggleGroupItem } from "../../src/components/ui/toggle-group"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "../../src/components/ui/table"
import { PageHeader, Price } from "../../src/components/commerce"
import { cn } from "../../src/lib/utils"
import { LOW_STOCK, products, type ExampleProduct } from "../data"
import { useProto } from "../store"
import { ExampleNotice, Thumb } from "./shared"

function Stock({ p }: { p: ExampleProduct }) {
  if (p.stock === 0) return <span className="text-muted-foreground tabular">Épuisé</span>
  const low = p.stock <= LOW_STOCK
  return (
    <span className={cn("inline-flex items-center gap-1 tabular", low && "font-medium text-warning")}>
      {low && <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-3.5" />}
      {p.stock} en stock
      {low && <span className="sr-only">, bientôt épuisé</span>}
    </span>
  )
}

function Visibility({ p }: { p: ExampleProduct }) {
  return p.status === "actif" ? <Badge variant="success">En vente</Badge> : <Badge variant="neutral">Brouillon</Badge>
}

type View = "tous" | "actif" | "brouillon" | "bas" | "epuise"
const VIEWS: Array<[View, string, (p: ExampleProduct) => boolean]> = [
  ["tous", "Tous", () => true],
  ["actif", "En vente", (p) => p.status === "actif"],
  ["brouillon", "Brouillons", (p) => p.status === "brouillon"],
  ["bas", "Stock bas", (p) => p.stock > 0 && p.stock <= LOW_STOCK],
  ["epuise", "Épuisés", (p) => p.stock === 0],
]

export function ProductsPage() {
  const proto = useProto()
  const [view, setView] = useState<View>("tous")
  const [q, setQ] = useState("")
  const [cat, setCat] = useState("toutes")
  const [csv, setCsv] = useState(false)
  const cats = [...new Set(products.map((p) => p.category))]
  const test = VIEWS.find((v) => v[0] === view)![2]
  const list = products.filter((p) => test(p) && (cat === "toutes" || p.category === cat) && (!q.trim() || p.name.toLowerCase().includes(q.trim().toLowerCase())))
  const csvAllowed = proto.plan !== "essentiel"

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        title="Produits"
        actions={
          <>
            <Button variant="outline" onClick={() => setCsv(true)} aria-label="Importer des produits">
              <HugeiconsIcon icon={FileImportIcon} strokeWidth={2} />
              Importer
            </Button>
            <Button asChild>
              <a href="#/produits/nouveau">
                <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                Ajouter un produit
              </a>
            </Button>
          </>
        }
      />
      <div className="-mx-4 overflow-x-auto px-4 [scrollbar-width:none] md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden">
        <ToggleGroup type="single" value={view} onValueChange={(v) => v && setView(v as View)} variant="outline" aria-label="Filtrer les produits" className="w-max">
          {VIEWS.map(([id, label, t]) => (
            <ToggleGroupItem key={id} value={id} className="px-3.5 whitespace-nowrap">
              {label}
              <span className="font-normal tabular">{products.filter(t).length}</span>
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
      </div>
      <div className="flex flex-col gap-2 sm:flex-row">
        <div className="relative flex-1 sm:max-w-sm">
          <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
          <input
            type="search"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Rechercher un produit"
            aria-label="Rechercher un produit"
            className="h-11 w-full rounded-lg border border-input bg-card pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 md:h-9 md:text-sm"
          />
        </div>
        <Select value={cat} onValueChange={setCat}>
          <SelectTrigger className="w-full bg-card sm:w-52" aria-label="Catégorie"><SelectValue /></SelectTrigger>
          <SelectContent>
            <SelectItem value="toutes">Toutes les catégories</SelectItem>
            {cats.map((c) => <SelectItem key={c} value={c}>{c}</SelectItem>)}
          </SelectContent>
        </Select>
      </div>
      <Card className="gap-0 overflow-hidden py-0">
        <ul className="md:hidden" aria-label="Produits">
          {list.map((p) => (
            <li key={p.id} className="border-b border-border/70 last:border-0">
              <a href={`#/produits/${p.id}`} className="flex items-center gap-3 px-4 py-3 active:bg-muted/60">
                <Thumb src={p.images[0]?.src} className="size-12" />
                <span className="flex min-w-0 flex-1 flex-col gap-1">
                  <span className="truncate text-[15px] font-medium">{p.name}</span>
                  <span className="text-[13px]"><Stock p={p} /></span>
                </span>
                <span className="flex flex-col items-end gap-1">
                  <Price amount={p.price} className="text-[15px]" />
                  <Visibility p={p} />
                </span>
                <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 text-muted-foreground/70" />
              </a>
            </li>
          ))}
        </ul>
        <Table className="hidden md:table">
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead>Produit</TableHead>
              <TableHead>Visibilité</TableHead>
              <TableHead>Stock</TableHead>
              <TableHead className="text-right">Prix</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.map((p) => (
              <TableRow key={p.id} className="relative">
                <TableCell>
                  <a href={`#/produits/${p.id}`} className="flex items-center gap-3 font-medium after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset">
                    <Thumb src={p.images[0]?.src} />
                    {p.name}
                  </a>
                </TableCell>
                <TableCell><Visibility p={p} /></TableCell>
                <TableCell><Stock p={p} /></TableCell>
                <TableCell className="text-right"><Price amount={p.price} /></TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>
      {list.length === 0 && <p className="text-center text-sm text-muted-foreground">Aucun produit ne correspond.</p>}
      <p className="text-center text-xs text-muted-foreground tabular">
        {list.length} produit{list.length > 1 ? "s" : ""} sur {products.length}
      </p>

      <Dialog open={csv} onOpenChange={setCsv}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              Importer des produits
              <Badge variant="neutral">Offre Pro</Badge>
            </DialogTitle>
            <DialogDescription>Ajoutez beaucoup de produits d’un coup depuis un tableur (Excel, Google Sheets).</DialogDescription>
          </DialogHeader>
          <ol className="flex list-decimal flex-col gap-2 pl-5 text-sm">
            <li>Téléchargez le modèle de fichier.</li>
            <li>Remplissez une ligne par produit{"\u00a0"}: nom, prix, stock, catégorie, description.</li>
            <li>Enregistrez au format CSV et importez-le ici. Vous ajoutez les photos ensuite.</li>
          </ol>
          {!csvAllowed && <p className="rounded-xl bg-muted px-4 py-3 text-sm text-muted-foreground">L’import est inclus dans les offres Pro et Business.</p>}
          <DialogFooter>
            <DialogClose asChild><Button variant="outline">Fermer</Button></DialogClose>
            {csvAllowed ? (
              <Button asChild>
                <label htmlFor="csv-file" className="cursor-pointer">
                  Choisir le fichier
                  <input
                    id="csv-file"
                    type="file"
                    accept=".csv,text/csv"
                    className="sr-only"
                    onChange={(e) => {
                      const f = e.target.files?.[0]
                      if (!f) return
                      setCsv(false)
                      toast.success(`${f.name} reçu`, { description: "Prototype\u00a0: le fichier n’est pas lu. Les produits seraient vérifiés avant d’être ajoutés." })
                    }}
                  />
                </label>
              </Button>
            ) : (
              <Button asChild><a href="#/offres">Voir les offres</a></Button>
            )}
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
