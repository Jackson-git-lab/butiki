import type { ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  Delete02Icon,
  Edit02Icon,
  InboxIcon,
  PlusSignIcon,
  Share01Icon,
  WhatsappIcon,
  Alert02Icon,
} from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Alert, AlertDescription, AlertTitle } from "../../src/components/ui/alert"
import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Checkbox } from "../../src/components/ui/checkbox"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from "../../src/components/ui/dialog"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "../../src/components/ui/dropdown-menu"
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "../../src/components/ui/empty"
import { Input } from "../../src/components/ui/input"
import { Kbd } from "../../src/components/ui/kbd"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Sheet, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle, SheetTrigger } from "../../src/components/ui/sheet"
import { Skeleton } from "../../src/components/ui/skeleton"
import { Spinner } from "../../src/components/ui/spinner"
import { Switch } from "../../src/components/ui/switch"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "../../src/components/ui/tabs"
import { Tooltip, TooltipContent, TooltipTrigger } from "../../src/components/ui/tooltip"
import { MetricCard, OrderStatusBadge, PageHeader, PaymentStatusBadge, Price } from "../../src/components/commerce"
import { Logo, LogoMark } from "../../src/components/logo"
import { getCountry } from "../../src/lib/countries"

function Block({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>{title}</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-wrap items-center gap-3">{children}</CardContent>
    </Card>
  )
}

export function ComponentsPage() {
  return (
    <div className="flex flex-col gap-5">
      <PageHeader title="Composants" meta={<Badge variant="info">shadcn/ui · Hugeicons</Badge>} />

      <Block title="Marque">
        <Logo className="h-8" />
        <LogoMark className="size-10" title="Butiki" />
      </Block>

      <Block title="Boutons">
        <Button>
          <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
          Ajouter un produit
        </Button>
        <Button variant="outline">
          <HugeiconsIcon icon={Share01Icon} strokeWidth={2} />
          Partager
        </Button>
        <Button variant="secondary">Secondaire</Button>
        <Button variant="ghost">Discret</Button>
        <Button variant="destructive">
          <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
          Supprimer
        </Button>
        <Button variant="link">Lien</Button>
        <Button disabled>
          <Spinner />
          Enregistrement…
        </Button>
        <Button size="xl" className="w-full sm:w-auto">Payer 24 500 FCFA</Button>
      </Block>

      <Block title="Statuts de commande et de paiement">
        {(["nouvelle", "payee", "en_preparation", "expediee", "livree", "annulee", "remboursee"] as const).map((s) => (
          <OrderStatusBadge key={s} status={s} />
        ))}
        <span className="basis-full" />
        {(["en_attente", "reussi", "echoue", "expire", "a_la_livraison", "rembourse"] as const).map((s) => (
          <PaymentStatusBadge key={s} status={s} />
        ))}
      </Block>

      <Card>
        <CardHeader>
          <CardTitle>Champs et choix</CardTitle>
        </CardHeader>
        <CardContent className="grid gap-6 md:grid-cols-2">
          <div className="flex flex-col gap-2">
            <Label htmlFor="c-name">Nom de la boutique</Label>
            <Input id="c-name" placeholder="Ex. : Chez Awa" />
          </div>
          <div className="flex flex-col gap-2">
            <Label htmlFor="c-phone">Téléphone</Label>
            <div className="flex gap-2">
              <span className="inline-flex h-11 items-center rounded-lg bg-secondary px-3 text-sm tabular md:h-9">+{getCountry().dial}</span>
              <Input id="c-phone" type="tel" inputMode="tel" placeholder="07 00 00 00 00" />
            </div>
          </div>
          <RadioGroup defaultValue="wave" aria-label="Moyen de paiement" className="gap-2">
            {[
              ["wave", "Wave", "Confirmez dans l’application Wave"],
              ["visa", "Carte Visa", "Page sécurisée du prestataire"],
              ["cod", "À la livraison", "Payez le livreur à la réception"],
            ].map(([v, l, d]) => (
              <Label
                key={v}
                htmlFor={`pm-${v}`}
                className="flex cursor-pointer items-start gap-3 rounded-xl bg-card p-3.5 font-normal shadow-card transition-shadow has-[[data-state=checked]]:shadow-[0_0_0_2px_var(--primary)]"
              >
                <RadioGroupItem value={v!} id={`pm-${v}`} className="mt-0.5" />
                <span className="flex flex-col gap-0.5">
                  <span className="text-sm font-medium">{l}</span>
                  <span className="text-xs text-muted-foreground">{d}</span>
                </span>
              </Label>
            ))}
          </RadioGroup>
          <div className="flex flex-col gap-4">
            <div className="flex items-center gap-3">
              <Checkbox id="c1" defaultChecked />
              <Label htmlFor="c1" className="font-normal">Retrait en boutique</Label>
            </div>
            <div className="flex items-center justify-between gap-3">
              <Label htmlFor="s1" className="font-normal">Paiement à la livraison</Label>
              <Switch id="s1" defaultChecked />
            </div>
            <Tabs defaultValue="jour">
              <TabsList className="w-full">
                <TabsTrigger value="jour">Jour</TabsTrigger>
                <TabsTrigger value="semaine">Semaine</TabsTrigger>
                <TabsTrigger value="mois">Mois</TabsTrigger>
              </TabsList>
              <TabsContent value="jour" className="pt-2 text-sm text-muted-foreground">Ventes du jour.</TabsContent>
              <TabsContent value="semaine" className="pt-2 text-sm text-muted-foreground">Ventes de la semaine.</TabsContent>
              <TabsContent value="mois" className="pt-2 text-sm text-muted-foreground">Ventes du mois.</TabsContent>
            </Tabs>
          </div>
        </CardContent>
      </Card>

      <Block title="Menus, dialogues, feuilles, notifications">
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button variant="outline">Actions du produit</Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent className="w-56" align="start">
            <DropdownMenuLabel>Produit exemple A</DropdownMenuLabel>
            <DropdownMenuItem>
              <HugeiconsIcon icon={Edit02Icon} strokeWidth={2} />
              Modifier
            </DropdownMenuItem>
            <DropdownMenuItem>
              <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
              Partager sur WhatsApp
            </DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem variant="destructive">
              <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
              Supprimer
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>

        <Dialog>
          <DialogTrigger asChild>
            <Button variant="outline">Confirmation</Button>
          </DialogTrigger>
          <DialogContent className="sm:max-w-md">
            <DialogHeader>
              <DialogTitle>Supprimer ce produit ?</DialogTitle>
              <DialogDescription>Il disparaîtra de votre boutique. Les commandes passées restent dans l’historique.</DialogDescription>
            </DialogHeader>
            <DialogFooter>
              <DialogClose asChild>
                <Button variant="outline">Annuler</Button>
              </DialogClose>
              <DialogClose asChild>
                <Button variant="destructive" onClick={() => toast("Produit supprimé")}>Supprimer</Button>
              </DialogClose>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        <Sheet>
          <SheetTrigger asChild>
            <Button variant="outline">Feuille</Button>
          </SheetTrigger>
          <SheetContent side="bottom" className="rounded-t-3xl sm:mx-auto sm:max-w-lg">
            <SheetHeader>
              <SheetTitle>Filtrer les commandes</SheetTitle>
              <SheetDescription>Par paiement et par statut.</SheetDescription>
            </SheetHeader>
            <div className="flex flex-col gap-3 px-4">
              <div className="flex items-center gap-3"><Checkbox id="f1" defaultChecked /><Label htmlFor="f1" className="font-normal">Payées</Label></div>
              <div className="flex items-center gap-3"><Checkbox id="f2" /><Label htmlFor="f2" className="font-normal">En attente de paiement</Label></div>
            </div>
            <SheetFooter>
              <Button size="lg">Afficher les résultats</Button>
            </SheetFooter>
          </SheetContent>
        </Sheet>

        <Button variant="outline" onClick={() => toast.success("Commande expédiée", { description: "Le client reçoit un SMS de suivi." })}>Notification</Button>
        <Button variant="outline" onClick={() => toast.error("Paiement échoué", { description: "Wave n’a pas confirmé. Le client peut réessayer." })}>Erreur</Button>

        <Tooltip>
          <TooltipTrigger asChild>
            <Button variant="ghost" size="icon" aria-label="Partager">
              <HugeiconsIcon icon={Share01Icon} strokeWidth={2} />
            </Button>
          </TooltipTrigger>
          <TooltipContent>Partager</TooltipContent>
        </Tooltip>
        <span className="text-sm text-muted-foreground">Recherche : <Kbd>⌘K</Kbd></span>
      </Block>

      <Alert variant="destructive">
        <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} />
        <AlertTitle>Wave est momentanément indisponible</AlertTitle>
        <AlertDescription>Vos clients peuvent payer par carte ou à la livraison en attendant.</AlertDescription>
      </Alert>

      <div className="grid gap-5 md:grid-cols-3">
        <MetricCard label="Ventes du mois" value={null} hint="Apparaît après votre première vente" />
        <Card className="gap-3 px-5">
          <Skeleton className="h-28 w-full rounded-lg" />
          <Skeleton className="h-4 w-2/3" />
          <Skeleton className="h-4 w-1/3" />
        </Card>
        <Card className="py-0">
          <Empty className="py-8">
            <EmptyHeader>
              <EmptyMedia variant="icon"><HugeiconsIcon icon={InboxIcon} strokeWidth={2} /></EmptyMedia>
              <EmptyTitle>Pas encore de commande</EmptyTitle>
              <EmptyDescription>Partagez votre boutique pour recevoir vos premières commandes.</EmptyDescription>
            </EmptyHeader>
            <EmptyContent>
              <Button size="sm">
                <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                Partager
              </Button>
            </EmptyContent>
          </Empty>
        </Card>
      </div>

      <Block title="Prix">
        <Price amount={12500} compareAt={15000} />
        <Price amount={5000} />
      </Block>
    </div>
  )
}
