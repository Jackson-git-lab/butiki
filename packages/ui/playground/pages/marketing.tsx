import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Copy01Icon, DiscountTagIcon, PlusSignIcon, Share08Icon, WhatsappIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Switch } from "../../src/components/ui/switch"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "../../src/components/ui/tabs"
import { Textarea } from "../../src/components/ui/textarea"
import { PageHeader } from "../../src/components/commerce"
import { formatFCFA, parseAmount } from "../../src/lib/utils"
import { products, shopExample, type ExampleProduct, type PromoCode } from "../data"
import { LinkPreview, ShareProductDialog } from "./share"
import { setProto, useProto } from "../store"
import { ExampleNotice, Thumb } from "./shared"
import { getCountry } from "../../src/lib/countries"

const NB = " "
const group = new Intl.NumberFormat("fr-FR")
const SHOP_URL = "exemple.butiki.ci"

const describe = (p: PromoCode) =>
  p.kind === "pourcentage" ? `−${p.value}${NB}% sur les articles` : p.kind === "montant" ? `−${formatFCFA(p.value)} sur les articles` : "Livraison offerte"

async function copy(text: string, what: string) {
  try {
    await navigator.clipboard.writeText(text)
    toast.success(`${what} copié`)
  } catch {
    toast.error("La copie n’a pas fonctionné", { description: "Sélectionnez le texte et copiez-le à la main." })
  }
}

export function MarketingPage() {
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Marketing" />
      <Tabs defaultValue="promos" className="gap-5">
        <TabsList className="self-start">
          <TabsTrigger value="promos">Codes promo</TabsTrigger>
          <TabsTrigger value="partage">Partage</TabsTrigger>
          <TabsTrigger value="referencement">Référencement</TabsTrigger>
        </TabsList>
        <TabsContent value="promos"><Promos /></TabsContent>
        <TabsContent value="partage"><ShareTab /></TabsContent>
        <TabsContent value="referencement"><Seo /></TabsContent>
      </Tabs>
    </div>
  )
}

/* ------------------------------ Codes promo ------------------------------ */

function Promos() {
  const proto = useProto()
  const [create, setCreate] = useState(false)
  const toggle = (code: string, active: boolean) => {
    setProto({ promos: proto.promos.map((p) => (p.code === code ? { ...p, active } : p)) })
    toast(active ? `${code} activé` : `${code} désactivé`, { description: active ? "Vos clients peuvent l’utiliser." : "Il n’est plus accepté dans le panier." })
  }
  return (
    <Card className="gap-0 pb-0">
      <CardHeader className="pb-4">
        <CardTitle>Codes promo</CardTitle>
        <CardDescription>Vos clients les saisissent dans le panier.</CardDescription>
        <CardAction>
          <Button onClick={() => setCreate(true)}>
            <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
            <span className="hidden sm:inline">Créer un code</span>
            <span className="sm:hidden">Créer</span>
          </Button>
        </CardAction>
      </CardHeader>
      <ul className="border-t border-border/70">
        {proto.promos.map((p) => (
          <li key={p.code} className="flex items-center gap-3 border-b border-border/70 px-6 py-4 last:border-0">
            <span aria-hidden className="grid size-10 shrink-0 place-items-center rounded-xl bg-secondary">
              <HugeiconsIcon icon={DiscountTagIcon} strokeWidth={1.8} className="size-5" />
            </span>
            <div className="flex min-w-0 flex-1 flex-col gap-0.5">
              <span className="flex flex-wrap items-center gap-2">
                <span className="font-mono text-sm font-semibold tracking-wide">{p.code}</span>
                {p.active ? <Badge variant="success">Actif</Badge> : <Badge variant="neutral">Inactif</Badge>}
              </span>
              <span className="text-sm text-muted-foreground">
                {describe(p)}
                {p.minimum > 0 && `, dès ${formatFCFA(p.minimum)}`}
                {p.ends && `, jusqu’au ${p.ends}`}
              </span>
              <span className="text-xs text-muted-foreground tabular">
                Utilisé {p.uses} fois{p.limit != null && ` sur ${p.limit}`}
              </span>
            </div>
            <Switch checked={p.active} onCheckedChange={(v) => toggle(p.code, v)} aria-label={`Code ${p.code} actif`} />
          </li>
        ))}
      </ul>
      <CreatePromo open={create} onOpenChange={setCreate} />
    </Card>
  )
}

function CreatePromo({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const proto = useProto()
  const [code, setCode] = useState("")
  const [kind, setKind] = useState<PromoCode["kind"]>("pourcentage")
  const [value, setValue] = useState<number | null>(null)
  const [minimum, setMinimum] = useState<number | null>(null)
  const [limit, setLimit] = useState("")
  const [tried, setTried] = useState(false)

  const clean = code.trim().toUpperCase()
  const errors = {
    code: !/^[A-Z0-9]{3,20}$/.test(clean)
      ? "De 3 à 20 lettres ou chiffres, sans espace."
      : proto.promos.some((p) => p.code === clean)
        ? "Ce code existe déjà."
        : null,
    value: kind === "livraison" ? null : !value ? "Indiquez la remise." : kind === "pourcentage" && value > 90 ? `90${NB}% au maximum.` : null,
  }
  const reset = () => {
    setCode("")
    setKind("pourcentage")
    setValue(null)
    setMinimum(null)
    setLimit("")
    setTried(false)
  }

  return (
    <Dialog
      open={open}
      onOpenChange={(o) => {
        onOpenChange(o)
        if (!o) reset()
      }}
    >
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>Créer un code promo</DialogTitle>
          <DialogDescription>Le code est accepté dans le panier dès qu’il est créé.</DialogDescription>
        </DialogHeader>
        <form
          id="promo-form"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (errors.code || errors.value) return
            setProto({
              promos: [
                { code: clean, kind, value: kind === "livraison" ? 0 : value!, minimum: minimum ?? 0, uses: 0, limit: limit ? Number(limit) : null, ends: null, active: true },
                ...proto.promos,
              ],
            })
            toast.success(`${clean} créé`, { description: "Partagez-le avec vos clients." })
            onOpenChange(false)
            reset()
          }}
        >
          <FieldGroup className="gap-4">
            <Field data-invalid={(tried && !!errors.code) || undefined}>
              <FieldLabel htmlFor="pc-code">Code</FieldLabel>
              <Input id="pc-code" value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} className="font-mono uppercase" placeholder={`Ex.${NB}: FETE2026`} aria-invalid={(tried && !!errors.code) || undefined} />
              {tried && errors.code ? <FieldError>{errors.code}</FieldError> : <FieldDescription>Court et facile à dire au téléphone.</FieldDescription>}
            </Field>
            <Field>
              <FieldLabel htmlFor="pc-kind">Type de remise</FieldLabel>
              <Select value={kind} onValueChange={(v) => setKind(v as PromoCode["kind"])}>
                <SelectTrigger id="pc-kind" className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="pourcentage">Pourcentage</SelectItem>
                  <SelectItem value="montant">Montant fixe</SelectItem>
                  <SelectItem value="livraison">Livraison offerte</SelectItem>
                </SelectContent>
              </Select>
            </Field>
            {kind !== "livraison" && (
              <Field data-invalid={(tried && !!errors.value) || undefined}>
                <FieldLabel htmlFor="pc-value">Remise</FieldLabel>
                <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                  <InputGroupInput id="pc-value" inputMode="numeric" className="tabular" value={value == null ? "" : group.format(value)} onChange={(e) => setValue(parseAmount(e.target.value))} aria-invalid={(tried && !!errors.value) || undefined} />
                  <InputGroupAddon align="inline-end"><InputGroupText>{kind === "pourcentage" ? "%" : getCountry().currencyLabel}</InputGroupText></InputGroupAddon>
                </InputGroup>
                {tried && errors.value && <FieldError>{errors.value}</FieldError>}
              </Field>
            )}
            <div className="grid gap-4 sm:grid-cols-2">
              <Field>
                <FieldLabel htmlFor="pc-min">Montant minimum</FieldLabel>
                <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                  <InputGroupInput id="pc-min" inputMode="numeric" className="tabular" value={minimum == null ? "" : group.format(minimum)} onChange={(e) => setMinimum(parseAmount(e.target.value))} />
                  <InputGroupAddon align="inline-end"><InputGroupText>{getCountry().currencyLabel}</InputGroupText></InputGroupAddon>
                </InputGroup>
                <FieldDescription>Facultatif.</FieldDescription>
              </Field>
              <Field>
                <FieldLabel htmlFor="pc-limit">Utilisations au maximum</FieldLabel>
                <Input id="pc-limit" inputMode="numeric" className="tabular" value={limit} onChange={(e) => setLimit(e.target.value.replace(/\D+/g, ""))} />
                <FieldDescription>Vide{NB}: illimité.</FieldDescription>
              </Field>
            </div>
          </FieldGroup>
        </form>
        <DialogFooter>
          <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
          <Button type="submit" form="promo-form">Créer le code</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

/* -------------------------------- Partage -------------------------------- */

function ShareTab() {
  const proto = useProto()
  const message = `Découvrez ma boutique en ligne${NB}: https://${SHOP_URL}`
  const [sharing, setSharing] = useState<ExampleProduct | null>(null)
  return (
    <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
      <Card>
        <CardHeader>
          <CardTitle>Le lien de votre boutique</CardTitle>
          <CardDescription>Mettez-le dans votre statut WhatsApp, votre bio Instagram ou TikTok.</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col gap-3">
          <div className="flex items-center gap-2 rounded-xl bg-muted px-4 py-3">
            <span className="min-w-0 flex-1 truncate font-medium">{SHOP_URL}</span>
            <Button variant="ghost" size="icon" className="size-9" aria-label="Copier le lien" onClick={() => copy(`https://${SHOP_URL}`, "Lien")}>
              <HugeiconsIcon icon={Copy01Icon} strokeWidth={2} />
            </Button>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button asChild>
              <a href={`https://wa.me/?text=${encodeURIComponent(message)}`} target="_blank" rel="noreferrer">
                <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                Partager sur WhatsApp
              </a>
            </Button>
            <Button asChild variant="outline">
              <a href={`https://www.facebook.com/sharer/sharer.php?u=${encodeURIComponent(`https://${SHOP_URL}`)}`} target="_blank" rel="noreferrer">
                Facebook
              </a>
            </Button>
          </div>
          <p className="text-xs text-muted-foreground">La boutique n’est visible qu’une fois publiée. Pendant l’essai, le lien affiche «{NB}Ouvre bientôt{NB}».</p>
          <div className="mt-2 rounded-2xl bg-muted/60 p-4">
            <LinkPreview image="/exemples/hero-elegance-1.webp" title={proto.shopName} text={proto.tagline} url={`https://${SHOP_URL}`} />
          </div>
        </CardContent>
      </Card>
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle>Partager un produit</CardTitle>
          <CardDescription>Le lien ouvre directement la page du produit, avec sa photo.</CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          {products.filter((p) => p.status === "actif").slice(0, 6).map((p) => (
            <li key={p.id} className="flex items-center gap-3 border-b border-border/70 px-6 py-3 last:border-0">
              <Thumb src={p.images[0]?.src} />
              <span className="min-w-0 flex-1 truncate text-sm font-medium">{p.name}</span>
              <Button variant="ghost" size="sm" aria-label={`Partager ${p.name}`} onClick={() => setSharing(p)}>
                <HugeiconsIcon icon={Share08Icon} strokeWidth={2} />
                Partager
              </Button>
            </li>
          ))}
        </ul>
      </Card>
      <Card className="lg:col-span-2">
        <CardHeader>
          <CardTitle>Affiche à imprimer</CardTitle>
          <CardDescription>Un QR code «{NB}Scannez pour commander{NB}» pour votre comptoir, votre étal ou vos sacs. Format A4, claire ou sombre.</CardDescription>
        </CardHeader>
        <CardContent>
          <Button asChild variant="outline">
            <a href="#/affiche">Préparer l’affiche</a>
          </Button>
        </CardContent>
      </Card>
      <ShareProductDialog product={sharing} onClose={() => setSharing(null)} />
    </div>
  )
}

/* ------------------------------ Référencement ------------------------------ */

function Seo() {
  const proto = useProto()
  const [title, setTitle] = useState(`${proto.shopName}, sacs et bijoux faits main à ${shopExample.city}`)
  const [desc, setDesc] = useState(`Sacs en pagne, bijoux en perles et soins naturels faits main à ${shopExample.city}. Livraison dans toute la ville, paiement par Wave ou à la livraison.`)
  return (
    <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
      <Card>
        <CardHeader>
          <CardTitle>Dans les résultats de recherche</CardTitle>
          <CardDescription>Le titre et la description que Google affiche pour votre boutique.</CardDescription>
        </CardHeader>
        <CardContent>
          <form
            noValidate
            onSubmit={(e) => {
              e.preventDefault()
              toast.success("Référencement enregistré", { description: "Google le prendra en compte à son prochain passage." })
            }}
            className="flex flex-col gap-4"
          >
            <Field>
              <FieldLabel htmlFor="seo-title">Titre</FieldLabel>
              <Input id="seo-title" value={title} maxLength={70} onChange={(e) => setTitle(e.target.value)} />
              <FieldDescription className="flex justify-between"><span>60 caractères environ.</span><span className="tabular">{title.length} / 70</span></FieldDescription>
            </Field>
            <Field>
              <FieldLabel htmlFor="seo-desc">Description</FieldLabel>
              <Textarea id="seo-desc" rows={4} value={desc} maxLength={160} onChange={(e) => setDesc(e.target.value)} />
              <FieldDescription className="flex justify-between"><span>Ce que vous vendez, où, et comment payer.</span><span className="tabular">{desc.length} / 160</span></FieldDescription>
            </Field>
            <Button type="submit" className="self-start">Enregistrer</Button>
          </form>
        </CardContent>
      </Card>
      <div className="flex flex-col gap-5">
        <Card>
          <CardHeader>
            <CardTitle>Aperçu</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="flex flex-col gap-1 rounded-xl border border-border/70 bg-background p-4">
              <span className="text-xs text-muted-foreground">{SHOP_URL}</span>
              <span className="text-lg leading-snug text-primary-ink">{title || "Titre de la boutique"}</span>
              <span className="line-clamp-2 text-sm text-muted-foreground">{desc || "Description de la boutique"}</span>
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>Plan du site</CardTitle>
            <CardDescription>Créé et mis à jour automatiquement à chaque nouveau produit. Rien à faire.</CardDescription>
          </CardHeader>
          <CardContent>
            <div className="flex items-center gap-2 rounded-xl bg-muted px-4 py-3 text-sm">
              <span className="min-w-0 flex-1 truncate">{SHOP_URL}/sitemap.xml</span>
              <Button variant="ghost" size="icon" className="size-9" aria-label="Copier l’adresse du plan du site" onClick={() => copy(`https://${SHOP_URL}/sitemap.xml`, "Adresse")}>
                <HugeiconsIcon icon={Copy01Icon} strokeWidth={2} />
              </Button>
            </div>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
