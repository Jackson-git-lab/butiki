import { HugeiconsIcon } from "@hugeicons/react"
import { PackageIcon, PlusSignIcon, ShoppingBag01Icon } from "@hugeicons/core-free-icons"

import {
  CommandDialog,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
  CommandSeparator,
} from "../../src/components/ui/command"
import { orders } from "../data"

/** Recherche globale (⌘K) : commandes, produits et actions rapides. */
export function SearchDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const go = (hash: string) => {
    window.location.hash = hash
    onOpenChange(false)
  }
  return (
    <CommandDialog open={open} onOpenChange={onOpenChange} title="Rechercher" description="Commandes, produits et actions">
      <CommandInput placeholder="Rechercher une commande, un produit…" />
      <CommandList>
        <CommandEmpty>Aucun résultat.</CommandEmpty>
        <CommandGroup heading="Actions">
          <CommandItem onSelect={() => go("/produits/nouveau")}>
            <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
            Ajouter un produit
          </CommandItem>
          <CommandItem onSelect={() => go("/commandes?vue=a_traiter")}>
            <HugeiconsIcon icon={ShoppingBag01Icon} strokeWidth={2} />
            Commandes à traiter
          </CommandItem>
        </CommandGroup>
        <CommandSeparator />
        <CommandGroup heading="Commandes récentes">
          {orders.slice(0, 4).map((o) => (
            <CommandItem key={o.id} value={`commande ${o.id} ${o.customer}`} onSelect={() => go(`/commandes/${o.id}`)}>
              <HugeiconsIcon icon={ShoppingBag01Icon} strokeWidth={2} />
              <span className="tabular">n° {o.id}</span>
              <span className="text-muted-foreground">{o.customer}</span>
            </CommandItem>
          ))}
        </CommandGroup>
        <CommandSeparator />
        <CommandGroup heading="Produits">
          <CommandItem onSelect={() => go("/produits")}>
            <HugeiconsIcon icon={PackageIcon} strokeWidth={2} />
            Produit exemple A
          </CommandItem>
        </CommandGroup>
      </CommandList>
    </CommandDialog>
  )
}
