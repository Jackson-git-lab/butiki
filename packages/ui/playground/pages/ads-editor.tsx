import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Add01Icon, ArrowDown01Icon, ArrowUp01Icon, Delete02Icon, Edit02Icon, FlashIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Switch } from "../../src/components/ui/switch"
import { ImageUploader, type UploadedImage } from "../../src/components/image-uploader"
import { cn } from "../../src/lib/utils"
import { adImage, products, type AdSlide, type AdTile } from "../data"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { categories, collectionHref } from "../storefront/frame"
import { setProto, useProto } from "../store"
import { untilLabel } from "../storefront/ads"

const NB = " "
const today = () => new Date().toISOString().slice(0, 10)

type Kind = "slide" | "tile"
type Draft = { kind: Kind; index: number | null; v: AdSlide }

const blank = (): AdSlide => ({ id: `n${Date.now()}`, image: "", title: "", text: "", cta: "Découvrir", href: "#/boutique/collection", tone: "sombre", active: true, until: null })

/** Gestion des espaces publicitaires de la boutique : bannières, emplacements promo, bandeau défilant, vente flash. */
export function AdsEditor() {
  const proto = useProto()
  const { slides, tiles, ticker } = proto.ads
  const [draft, setDraft] = useState<Draft | null>(null)
  const [remove, setRemove] = useState<{ kind: Kind; index: number } | null>(null)
  const [msg, setMsg] = useState("")

  const save = (patch: Partial<typeof proto.ads>) => setProto({ ads: { ...proto.ads, ...patch, edited: true } })
  const move = <T,>(list: T[], i: number, d: -1 | 1) => {
    const out = [...list]
    const j = i + d
    if (j < 0 || j >= out.length) return out
    ;[out[i], out[j]] = [out[j]!, out[i]!]
    return out
  }
  const status = (s: { active: boolean; until?: string | null }) => {
    if (!s.active) return <Badge variant="neutral">Masquée</Badge>
    if (s.until && s.until < today()) return <Badge variant="warning">Terminée</Badge>
    return <Badge variant="success">Affichée</Badge>
  }

  const row = (kind: Kind, item: AdSlide | AdTile, i: number, count: number) => (
    <li key={item.id} className="flex items-center gap-3 border-b border-border/60 py-3 last:border-0">
      <img src={adImage(item.image, proto.template)} alt="" width={96} height={54} className={cn("aspect-video w-24 shrink-0 rounded-lg bg-muted object-cover", !item.active && "opacity-50")} />
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <span className="truncate text-sm font-medium">{item.title || "Sans titre"}</span>
        <span className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
          {status(item as AdSlide)}
          {"until" in item && item.until && <span>Jusqu’au {untilLabel(item.until)}</span>}
        </span>
      </div>
      <div className="flex shrink-0 items-center">
        <Button variant="ghost" size="icon" aria-label={`Monter «${NB}${item.title}${NB}»`} disabled={i === 0} onClick={() => (kind === "slide" ? save({ slides: move(slides, i, -1) }) : save({ tiles: move(tiles, i, -1) }))}>
          <HugeiconsIcon icon={ArrowUp01Icon} strokeWidth={2} />
        </Button>
        <Button variant="ghost" size="icon" aria-label={`Descendre «${NB}${item.title}${NB}»`} disabled={i === count - 1} onClick={() => (kind === "slide" ? save({ slides: move(slides, i, 1) }) : save({ tiles: move(tiles, i, 1) }))}>
          <HugeiconsIcon icon={ArrowDown01Icon} strokeWidth={2} />
        </Button>
        <Button variant="ghost" size="icon" aria-label={`Modifier «${NB}${item.title}${NB}»`} onClick={() => setDraft({ kind, index: i, v: { ...blank(), ...item } })}>
          <HugeiconsIcon icon={Edit02Icon} strokeWidth={2} />
        </Button>
        <Button variant="ghost" size="icon" aria-label={`Supprimer «${NB}${item.title}${NB}»`} onClick={() => setRemove({ kind, index: i })}>
          <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
        </Button>
      </div>
    </li>
  )

  return (
    <>
      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        <Card>
          <CardHeader>
            <CardTitle>Bannières défilantes</CardTitle>
            <CardDescription>En haut de l’accueil, elles défilent toutes les 6{NB}secondes. Le client peut les arrêter.</CardDescription>
            <CardAction>
              <Button size="sm" variant="outline" disabled={slides.length >= 5} onClick={() => setDraft({ kind: "slide", index: null, v: blank() })}>
                <HugeiconsIcon icon={Add01Icon} strokeWidth={2} />
                Ajouter
              </Button>
            </CardAction>
          </CardHeader>
          <CardContent>
            {slides.length ? <ul>{slides.map((s, i) => row("slide", s, i, slides.length))}</ul> : <p className="text-sm text-muted-foreground">Aucune bannière. L’accueil commence directement par les produits.</p>}
            <p className="mt-2 text-xs text-muted-foreground">5 bannières au plus. La première est celle que vos clients voient en arrivant.</p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Emplacements promo</CardTitle>
            <CardDescription>Des encarts au milieu de l’accueil, pour mettre un rayon ou une offre en avant.</CardDescription>
            <CardAction>
              <Button size="sm" variant="outline" disabled={tiles.length >= 4} onClick={() => setDraft({ kind: "tile", index: null, v: { ...blank(), tone: "clair" } })}>
                <HugeiconsIcon icon={Add01Icon} strokeWidth={2} />
                Ajouter
              </Button>
            </CardAction>
          </CardHeader>
          <CardContent>
            {tiles.length ? <ul>{tiles.map((t, i) => row("tile", { ...t, cta: "", until: null }, i, tiles.length))}</ul> : <p className="text-sm text-muted-foreground">Aucun emplacement.</p>}
            <p className="mt-2 text-xs text-muted-foreground">4 emplacements au plus. Leur place dépend du modèle choisi.</p>
          </CardContent>
        </Card>
      </div>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        <Card>
          <CardHeader>
            <CardTitle>Bandeau défilant</CardTitle>
            <CardDescription>Une ligne de messages tout en haut de chaque page. La livraison offerte s’y ajoute d’elle-même.</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-3">
            <ul className="flex flex-col gap-2">
              {ticker.map((t, i) => (
                <li key={`${t}-${i}`} className="flex items-center gap-2 rounded-lg bg-muted/60 py-1 pr-1 pl-3 text-sm">
                  <span className="min-w-0 flex-1 truncate">{t}</span>
                  <Button variant="ghost" size="icon" aria-label={`Retirer «${NB}${t}${NB}»`} onClick={() => save({ ticker: ticker.filter((_, j) => j !== i) })}>
                    <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                  </Button>
                </li>
              ))}
            </ul>
            <form
              className="flex gap-2"
              onSubmit={(e) => {
                e.preventDefault()
                if (!msg.trim()) return
                save({ ticker: [...ticker, msg.trim()] })
                setMsg("")
              }}
            >
              <Label htmlFor="ad-msg" className="sr-only">Nouveau message</Label>
              <Input id="ad-msg" value={msg} maxLength={70} onChange={(e) => setMsg(e.target.value)} placeholder="Par exemple : Nouveautés chaque vendredi" disabled={ticker.length >= 5} />
              <Button type="submit" variant="outline" disabled={!msg.trim() || ticker.length >= 5}>Ajouter</Button>
            </form>
          </CardContent>
        </Card>

        <FlashCard />
      </div>

      <Dialog open={!!draft} onOpenChange={(o) => !o && setDraft(null)}>
        {draft && <DraftForm draft={draft} onCancel={() => setDraft(null)} onSave={(v) => {
          const list = draft.kind === "slide" ? slides : tiles
          const item = draft.kind === "slide" ? v : ({ id: v.id, image: v.image, title: v.title, text: v.text, href: v.href, tone: v.tone, active: v.active } satisfies AdTile)
          const next = draft.index === null ? [...list, item] : list.map((x, j) => (j === draft.index ? item : x))
          save(draft.kind === "slide" ? { slides: next as AdSlide[] } : { tiles: next as AdTile[] })
          setDraft(null)
          toast.success(draft.index === null ? "Publicité ajoutée" : "Publicité enregistrée", { description: v.active ? "Visible sur l’accueil de la boutique." : "Masquée pour l’instant." })
        }} />}
      </Dialog>

      <Dialog open={!!remove} onOpenChange={(o) => !o && setRemove(null)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Supprimer cette publicité{" "}?</DialogTitle>
            <DialogDescription>Elle disparaît de la boutique. Pour la garder sans l’afficher, masquez-la plutôt.</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
            <Button
              variant="destructive"
              onClick={() => {
                if (!remove) return
                if (remove.kind === "slide") save({ slides: slides.filter((_, j) => j !== remove.index) })
                else save({ tiles: tiles.filter((_, j) => j !== remove.index) })
                setRemove(null)
                toast("Publicité supprimée")
              }}
            >
              Supprimer
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  )
}

function DraftForm({ draft, onCancel, onSave }: { draft: Draft; onCancel: () => void; onSave: (v: AdSlide) => void }) {
  const { template } = useProto()
  const [v, setV] = useState(draft.v)
  const [img, setImg] = useState<UploadedImage[]>(draft.v.image ? [{ id: "i", src: adImage(draft.v.image, template), name: "Image actuelle" }] : [])
  const [tried, setTried] = useState(false)
  const slide = draft.kind === "slide"
  const set = (p: Partial<AdSlide>) => setV((x) => ({ ...x, ...p }))
  const errTitle = !v.title.trim() ? "Donnez un titre." : ""
  const errImg = !img.length ? "Ajoutez une image." : ""
  const errHref = !v.href.startsWith("#/boutique") ? "Choisissez une page de votre boutique." : ""
  return (
    <DialogContent className="max-h-[90svh] overflow-y-auto sm:max-w-lg">
      <DialogHeader>
        <DialogTitle>{draft.index === null ? (slide ? "Nouvelle bannière" : "Nouvel emplacement") : slide ? "Modifier la bannière" : "Modifier l’emplacement"}</DialogTitle>
        <DialogDescription>{slide ? "Format paysage, 2000 × 1000 pixels de préférence." : "Format paysage ou carré."}</DialogDescription>
      </DialogHeader>
      <form
        noValidate
        className="flex flex-col gap-4"
        onSubmit={(e) => {
          e.preventDefault()
          setTried(true)
          if (errTitle || errImg || errHref) return
          onSave({ ...v, title: v.title.trim(), text: v.text.trim(), image: img[0]!.src })
        }}
      >
        <Field>
          <FieldLabel htmlFor="ad-img">Image</FieldLabel>
          <ImageUploader value={img} onChange={setImg} max={1} inputId="ad-img" />
          {tried && errImg && <FieldDescription className="text-danger">{errImg}</FieldDescription>}
        </Field>
        <Field>
          <FieldLabel htmlFor="ad-title">Titre</FieldLabel>
          <Input id="ad-title" value={v.title} maxLength={50} onChange={(e) => set({ title: e.target.value })} aria-invalid={(tried && !!errTitle) || undefined} />
          {tried && errTitle && <FieldDescription className="text-danger">{errTitle}</FieldDescription>}
        </Field>
        <Field>
          <FieldLabel htmlFor="ad-text">Texte</FieldLabel>
          <Input id="ad-text" value={v.text} maxLength={90} onChange={(e) => set({ text: e.target.value })} />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          {slide && (
            <Field>
              <FieldLabel htmlFor="ad-cta">Texte du bouton</FieldLabel>
              <Input id="ad-cta" value={v.cta} maxLength={24} onChange={(e) => set({ cta: e.target.value })} />
            </Field>
          )}
          <Field>
            <FieldLabel htmlFor="ad-href">Lien vers</FieldLabel>
            <Select value={v.href} onValueChange={(h) => set({ href: h })}>
              <SelectTrigger id="ad-href" className="h-11 w-full md:h-9">
                <SelectValue placeholder="Choisir une page" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="#/boutique/collection">Tous les produits</SelectItem>
                <SelectItem value="#/boutique/collection?tri=promotions">Promotions</SelectItem>
                {categories.map((c) => (
                  <SelectItem key={c} value={collectionHref(c)}>Rayon {c}</SelectItem>
                ))}
                {products.filter((p) => p.status === "actif").map((p) => (
                  <SelectItem key={p.id} value={`#/boutique/produit/${p.id}`}>Produit{NB}: {p.name}</SelectItem>
                ))}
              </SelectContent>
            </Select>
            {tried && errHref && <FieldDescription className="text-danger">{errHref}</FieldDescription>}
          </Field>
        </div>
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-2 text-sm font-medium">Couleur du texte</legend>
          <RadioGroup value={v.tone} onValueChange={(t) => set({ tone: t as AdSlide["tone"] })} className="flex gap-4">
            <Label htmlFor="ad-tone-s" className="flex min-h-11 items-center gap-2 font-normal"><RadioGroupItem id="ad-tone-s" value="sombre" />Blanc, sur image sombre</Label>
            <Label htmlFor="ad-tone-c" className="flex min-h-11 items-center gap-2 font-normal"><RadioGroupItem id="ad-tone-c" value="clair" />Noir, sur image claire</Label>
          </RadioGroup>
        </fieldset>
        {slide && (
          <Field>
            <FieldLabel htmlFor="ad-terms">Conditions de l’offre (si c’est une promotion)</FieldLabel>
            <Input id="ad-terms" value={v.terms ?? ""} maxLength={140} onChange={(e) => set({ terms: e.target.value || undefined })} placeholder="Ex. : dès 10 000 FCFA d’achat, un code par commande" />
            <FieldDescription>La loi demande que les conditions d’une promotion soient claires et faciles à trouver (n°{NB}2013-546, article{NB}11).</FieldDescription>
          </Field>
        )}
        {slide && (
          <Field>
            <FieldLabel htmlFor="ad-until">Fin de la diffusion (facultatif)</FieldLabel>
            <Input id="ad-until" type="date" min={today()} value={v.until ?? ""} onChange={(e) => set({ until: e.target.value || null })} />
            <FieldDescription>Après cette date, la bannière disparaît d’elle-même.</FieldDescription>
          </Field>
        )}
        <div className="flex min-h-11 items-center justify-between gap-3">
          <Label htmlFor="ad-active">Afficher sur la boutique</Label>
          <Switch id="ad-active" checked={v.active} onCheckedChange={(a) => set({ active: a })} />
        </div>
        <DialogFooter>
          <Button type="button" variant="outline" onClick={onCancel}>Annuler</Button>
          <Button type="submit">Enregistrer</Button>
        </DialogFooter>
      </form>
    </DialogContent>
  )
}

/** Vente flash : le compte à rebours de l'accueil suit la date choisie ici. */
function FlashCard() {
  const { flashEndsAt } = useProto()
  const on = !!flashEndsAt && flashEndsAt > Date.now()
  const toLocal = (t: number) => {
    const d = new Date(t - new Date().getTimezoneOffset() * 60000)
    return d.toISOString().slice(0, 16)
  }
  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex items-center gap-2">
          <HugeiconsIcon icon={FlashIcon} strokeWidth={2} className="size-4" />
          Vente flash
        </CardTitle>
        <CardDescription>Affiche vos produits en promotion avec un compte à rebours, jusqu’à la date choisie.</CardDescription>
        <CardAction>
          <Switch aria-label="Vente flash" checked={on} onCheckedChange={(v) => setProto({ flashEndsAt: v ? Date.now() + 3 * 86_400_000 : null })} />
        </CardAction>
      </CardHeader>
      <CardContent className="flex flex-col gap-2">
        <Field>
          <FieldLabel htmlFor="flash-end">Se termine le</FieldLabel>
          <Input id="flash-end" type="datetime-local" disabled={!on} min={toLocal(Date.now())} value={on ? toLocal(flashEndsAt!) : ""} onChange={(e) => e.target.value && setProto({ flashEndsAt: new Date(e.target.value).getTime() })} />
          <FieldDescription>Les produits affichés sont ceux qui ont un prix barré. Le compte à rebours est réel{NB}: à la fin, la section disparaît.</FieldDescription>
        </Field>
      </CardContent>
    </Card>
  )
}
