import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Delete02Icon, Location01Icon, PencilEdit02Icon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Switch } from "../../src/components/ui/switch"
import { PageHeader } from "../../src/components/commerce"
import { formatFCFA, parseAmount } from "../../src/lib/utils"
import { shopExample, type DeliveryZone } from "../data"
import { setProto, useProto } from "../store"
import { ExampleNotice } from "./shared"
import { getCountry } from "../../src/lib/countries"

const NB = " "
const group = new Intl.NumberFormat("fr-FR")

/** Livraison : zones et frais par commune, livraison offerte, retrait, paiement à la livraison (A.5.1). */
export function DeliveryPage() {
  const proto = useProto()
  const [edit, setEdit] = useState<DeliveryZone | "new" | null>(null)
  const [freeFrom, setFreeFrom] = useState<number | null>(Number.isFinite(proto.freeFrom) ? proto.freeFrom : null)

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Livraison" />

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle>Zones de livraison</CardTitle>
          <CardDescription>Le client choisit sa commune, le prix de la zone s’applique.</CardDescription>
          <CardAction>
            <Button onClick={() => setEdit("new")}>
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
              <span className="hidden sm:inline">Ajouter une zone</span>
              <span className="sm:hidden">Ajouter</span>
            </Button>
          </CardAction>
        </CardHeader>
        {proto.zones.length ? (
          <ul className="border-t border-border/70">
            {proto.zones.map((z) => (
              <li key={z.id} className="flex items-start gap-3 border-b border-border/70 px-6 py-4 last:border-0">
                <span aria-hidden className="grid size-10 shrink-0 place-items-center rounded-xl bg-secondary">
                  <HugeiconsIcon icon={Location01Icon} strokeWidth={1.8} className="size-5" />
                </span>
                <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                  <span className="flex flex-wrap items-baseline justify-between gap-x-3">
                    <span className="font-medium">{z.name}</span>
                    <span className="font-medium tabular">{formatFCFA(z.fee)}</span>
                  </span>
                  <span className="text-sm text-muted-foreground">{z.areas.join(", ")}</span>
                  <span className="text-xs text-muted-foreground">Délai annoncé{NB}: {z.delay}</span>
                </div>
                <Button variant="ghost" size="icon" className="size-9 shrink-0" aria-label={`Modifier la zone ${z.name}`} onClick={() => setEdit(z)}>
                  <HugeiconsIcon icon={PencilEdit02Icon} strokeWidth={2} />
                </Button>
              </li>
            ))}
          </ul>
        ) : (
          <p className="border-t border-border/70 px-6 py-8 text-center text-sm text-muted-foreground">
            Aucune zone. Ajoutez-en une, ou proposez seulement le retrait à la boutique.
          </p>
        )}
      </Card>

      <div className="grid gap-5 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Livraison offerte</CardTitle>
            <CardDescription>Au-delà de ce montant d’articles, la livraison est gratuite pour le client.</CardDescription>
          </CardHeader>
          <CardContent>
            <Field>
              <FieldLabel htmlFor="free-from">À partir de</FieldLabel>
              <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                <InputGroupInput id="free-from" inputMode="numeric" className="tabular" value={freeFrom == null ? "" : group.format(freeFrom)} onChange={(e) => setFreeFrom(parseAmount(e.target.value))} />
                <InputGroupAddon align="inline-end"><InputGroupText>{getCountry().currencyLabel}</InputGroupText></InputGroupAddon>
              </InputGroup>
              <FieldDescription>Vide{NB}: jamais offerte. Affiché en haut de votre boutique.</FieldDescription>
            </Field>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>Autres options</CardTitle>
          </CardHeader>
          <CardContent className="flex flex-col">
            <div className="flex items-start justify-between gap-4 border-b border-border/70 pb-4">
              <label htmlFor="pickup" className="flex flex-col gap-0.5">
                <span className="text-sm font-medium">Retrait à la boutique</span>
                <span className="text-sm text-muted-foreground">Gratuit, {shopExample.address}</span>
              </label>
              <Switch id="pickup" checked={proto.pickup} onCheckedChange={(v) => setProto({ pickup: v })} />
            </div>
            <div className="flex items-start justify-between gap-4 pt-4">
              <label htmlFor="cod" className="flex flex-col gap-0.5">
                <span className="text-sm font-medium">Paiement à la livraison</span>
                <span className="text-sm text-muted-foreground">Le client paie le livreur en espèces ou par Wave.</span>
              </label>
              <Switch id="cod" checked={proto.cod} onCheckedChange={(v) => setProto({ cod: v })} />
            </div>
          </CardContent>
        </Card>
      </div>

      <div className="flex justify-end">
        <Button
          onClick={() => {
            setProto({ freeFrom: freeFrom ?? Infinity, deliverySet: true })
            toast.success("Livraison enregistrée", { description: "Vos clients voient ces prix dans la boutique." })
          }}
        >
          Enregistrer
        </Button>
      </div>

      <ZoneDialog zone={edit} onClose={() => setEdit(null)} />
    </div>
  )
}

function ZoneDialog({ zone, onClose }: { zone: DeliveryZone | "new" | null; onClose: () => void }) {
  const proto = useProto()
  const current = zone && zone !== "new" ? zone : null
  const [name, setName] = useState("")
  const [areas, setAreas] = useState("")
  const [fee, setFee] = useState<number | null>(null)
  const [delay, setDelay] = useState("")
  const [tried, setTried] = useState(false)
  const [seed, setSeed] = useState<DeliveryZone | "new" | null>(null)
  // Préremplir à l'ouverture.
  if (zone !== seed) {
    setSeed(zone)
    setName(current?.name ?? "")
    setAreas(current?.areas.join(", ") ?? "")
    setFee(current?.fee ?? null)
    setDelay(current?.delay ?? `24${NB}h`)
    setTried(false)
  }
  const list = areas.split(",").map((a) => a.trim()).filter(Boolean)
  const taken = list.filter((a) => proto.zones.some((z) => z.id !== current?.id && z.areas.includes(a)))
  const errors = {
    name: name.trim() ? null : "Donnez un nom à la zone.",
    areas: !list.length ? "Indiquez au moins une commune ou un quartier." : taken.length ? `${taken.join(", ")} ${taken.length > 1 ? "sont" : "est"} déjà dans une autre zone.` : null,
    fee: fee == null ? "Indiquez le prix de la livraison." : null,
  }

  return (
    <Dialog open={!!zone} onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{current ? "Modifier la zone" : "Ajouter une zone"}</DialogTitle>
          <DialogDescription>Regroupez les communes qui ont le même prix de livraison.</DialogDescription>
        </DialogHeader>
        <form
          id="zone-form"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (Object.values(errors).some(Boolean)) return
            const z: DeliveryZone = { id: current?.id ?? `z${Date.now()}`, name: name.trim(), areas: list, fee: fee!, delay: delay.trim() || `24${NB}h` }
            setProto({ zones: current ? proto.zones.map((x) => (x.id === z.id ? z : x)) : [...proto.zones, z] })
            toast.success(current ? "Zone modifiée" : "Zone ajoutée")
            onClose()
          }}
        >
          <FieldGroup className="gap-4">
            <Field data-invalid={(tried && !!errors.name) || undefined}>
              <FieldLabel htmlFor="z-name">Nom de la zone</FieldLabel>
              <Input id="z-name" value={name} onChange={(e) => setName(e.target.value)} placeholder={`Ex.${NB}: Abidjan sud`} aria-invalid={(tried && !!errors.name) || undefined} />
              {tried && errors.name && <FieldError>{errors.name}</FieldError>}
            </Field>
            <Field data-invalid={(tried && !!errors.areas) || undefined}>
              <FieldLabel htmlFor="z-areas">Communes ou quartiers</FieldLabel>
              <Input id="z-areas" value={areas} onChange={(e) => setAreas(e.target.value)} placeholder="Koumassi, Port-Bouët" aria-invalid={(tried && !!errors.areas) || undefined} />
              {tried && errors.areas ? <FieldError>{errors.areas}</FieldError> : <FieldDescription>Séparés par des virgules.</FieldDescription>}
            </Field>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field data-invalid={(tried && !!errors.fee) || undefined}>
                <FieldLabel htmlFor="z-fee">Prix</FieldLabel>
                <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                  <InputGroupInput id="z-fee" inputMode="numeric" className="tabular" value={fee == null ? "" : group.format(fee)} onChange={(e) => setFee(parseAmount(e.target.value))} aria-invalid={(tried && !!errors.fee) || undefined} />
                  <InputGroupAddon align="inline-end"><InputGroupText>{getCountry().currencyLabel}</InputGroupText></InputGroupAddon>
                </InputGroup>
                {tried && errors.fee && <FieldError>{errors.fee}</FieldError>}
              </Field>
              <Field>
                <FieldLabel htmlFor="z-delay">Délai annoncé</FieldLabel>
                <Input id="z-delay" value={delay} onChange={(e) => setDelay(e.target.value)} />
              </Field>
            </div>
          </FieldGroup>
        </form>
        <DialogFooter className="sm:justify-between">
          {current ? (
            <Button
              variant="ghost"
              className="text-danger hover:bg-danger-soft hover:text-danger"
              onClick={() => {
                setProto({ zones: proto.zones.filter((z) => z.id !== current.id) })
                toast(`Zone ${current.name} supprimée`)
                onClose()
              }}
            >
              <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
              Supprimer
            </Button>
          ) : (
            <span />
          )}
          <div className="flex flex-col-reverse gap-2 sm:flex-row">
            <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
            <Button type="submit" form="zone-form">{current ? "Enregistrer" : "Ajouter la zone"}</Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
