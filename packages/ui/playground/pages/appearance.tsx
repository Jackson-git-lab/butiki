import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Globe02Icon, LockIcon, ViewIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Textarea } from "../../src/components/ui/textarea"
import { ImageUploader, type UploadedImage } from "../../src/components/image-uploader"
import { AdsEditor } from "./ads-editor"
import { PageHeader } from "../../src/components/commerce"
import { cn } from "../../src/lib/utils"
import { shopExample } from "../data"
import { setProto, useProto } from "../store"
import { COLOR_NAMES, COLORS, TEMPLATES, TemplatePreview } from "./onboarding"
import { ExampleNotice } from "./shared"
import { formatPhone, getCountry } from "../../src/lib/countries"

const NB = " "

/** Boutique : modèle, logo, couleur, bannière, pages, adresse, publication (A.5.1). */
export function AppearancePage() {
  const proto = useProto()
  const [logo, setLogo] = useState<UploadedImage[]>([])
  const [tagline, setTagline] = useState(proto.tagline)
  const [about, setAbout] = useState(`${proto.shopName} fabrique à ${shopExample.city} des sacs, bijoux et accessoires en pagne, cousus à la main en petites séries.`)
  const [phone, setPhone] = useState(formatPhone(shopExample.phone))
  const [address, setAddress] = useState(shopExample.address)
  const [hours, setHours] = useState(shopExample.hours)
  const [unpublish, setUnpublish] = useState(false)
  const slug = proto.shopName.toLowerCase().normalize("NFD").replace(/[̀-ͯ]/g, "").replace(/[^a-z0-9]+/g, "")

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        title="Apparence"
        actions={
          <Button asChild variant="outline">
            <a href="#/boutique">
              <HugeiconsIcon icon={ViewIcon} strokeWidth={2} />
              Voir ma boutique
            </a>
          </Button>
        }
      />

      {/* Publication */}
      <Card>
        <CardHeader>
          <CardTitle className="flex flex-wrap items-center gap-2">
            {slug}.butiki.ci
            {proto.published ? <Badge variant="success">En ligne</Badge> : <Badge variant="neutral">Pas encore en ligne</Badge>}
          </CardTitle>
          <CardDescription>
            {proto.published
              ? "Vos clients peuvent commander. Dépublier affiche « Ouvre bientôt » sans rien supprimer."
              : "Vos clients voient « Ouvre bientôt ». Choisissez une offre pour ouvrir la boutique."}
          </CardDescription>
          <CardAction>
            {proto.published ? (
              <Button variant="outline" onClick={() => setUnpublish(true)}>Dépublier</Button>
            ) : (
              <Button asChild>
                <a href="#/offres">Publier</a>
              </Button>
            )}
          </CardAction>
        </CardHeader>
      </Card>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        {/* Modèle */}
        <Card>
          <CardHeader>
            <CardTitle>Modèle</CardTitle>
            <CardDescription>La mise en page de la boutique. Vous pouvez en changer à tout moment.</CardDescription>
          </CardHeader>
          <CardContent>
            <RadioGroup value={proto.template} onValueChange={(v) => setProto({ template: v as typeof proto.template })} aria-label="Modèle de boutique" className="gap-2">
              {TEMPLATES.map((t) => (
                <Label
                  key={t.id}
                  htmlFor={`ap-tpl-${t.id}`}
                  className={cn(
                    "flex cursor-pointer items-center gap-3 rounded-xl p-3 font-normal shadow-[inset_0_0_0_1px_var(--border)] transition-shadow",
                    proto.template === t.id && "shadow-[inset_0_0_0_2px_var(--primary)]",
                  )}
                >
                  <RadioGroupItem value={t.id} id={`ap-tpl-${t.id}`} />
                  <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                    <span className="text-sm font-medium">{t.name}</span>
                    <span className="text-[13px] text-muted-foreground">{t.desc}</span>
                  </span>
                  <TemplatePreview id={t.id} color={proto.shopColor} />
                </Label>
              ))}
            </RadioGroup>
          </CardContent>
        </Card>

        {/* Logo et couleur */}
        <Card>
          <CardHeader>
            <CardTitle>Logo et couleur</CardTitle>
            <CardDescription>La couleur s’applique aux boutons et aux liens de la boutique.</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-5">
            <Field>
              <FieldLabel htmlFor="ap-logo">Logo</FieldLabel>
              <ImageUploader value={logo} onChange={setLogo} max={1} inputId="ap-logo" />
              <FieldDescription>Carré de préférence. Sans logo, le nom de la boutique s’affiche.</FieldDescription>
            </Field>
            <fieldset className="flex flex-col gap-3">
              <legend className="mb-3 text-sm font-medium">Couleur</legend>
              <RadioGroup value={proto.shopColor} onValueChange={(v) => setProto({ shopColor: v })} aria-label="Couleur de la boutique" className="flex flex-wrap gap-2.5">
                {COLORS.map((c, i) => (
                  <Label
                    key={c}
                    htmlFor={`ap-col-${i}`}
                    className={cn(
                      "relative grid size-11 cursor-pointer place-items-center rounded-full",
                      proto.shopColor === c && "ring-2 ring-ring ring-offset-2 ring-offset-background",
                    )}
                  >
                    <RadioGroupItem value={c} id={`ap-col-${i}`} className="sr-only" aria-label={COLOR_NAMES[i]} />
                    <span className="size-9 rounded-full shadow-[inset_0_0_0_1px_rgb(0_0_0/0.1)]" style={{ background: c }} aria-hidden />
                  </Label>
                ))}
              </RadioGroup>
              <p className="text-xs text-muted-foreground">Couleur choisie{NB}: {COLOR_NAMES[COLORS.indexOf(proto.shopColor)] ?? "personnalisée"}. Toutes restent lisibles en plein soleil.</p>
            </fieldset>
          </CardContent>
        </Card>
      </div>

      {/* Accueil : phrase et publicités */}
      <Card>
        <CardHeader>
          <CardTitle>Phrase d’accueil</CardTitle>
          <CardDescription>Affichée en bas de chaque page et dans les résultats de recherche.</CardDescription>
        </CardHeader>
        <CardContent>
          <Field>
            <FieldLabel htmlFor="ap-tagline" className="sr-only">Phrase d’accueil</FieldLabel>
            <Textarea id="ap-tagline" rows={2} maxLength={120} value={tagline} onChange={(e) => setTagline(e.target.value)} />
            <FieldDescription className="flex justify-between"><span>Ce que vous vendez, en une phrase.</span><span className="tabular">{tagline.length} / 120</span></FieldDescription>
          </Field>
        </CardContent>
      </Card>

      <section aria-labelledby="ads-title" className="flex flex-col gap-5">
        <div className="flex flex-col gap-1 pt-2">
          <h2 id="ads-title" className="text-lg font-semibold tracking-tight">Publicités de la boutique</h2>
          <p className="text-sm text-muted-foreground">Vos propres promotions, sur chaque modèle. Les changements sont visibles tout de suite dans l’aperçu.</p>
        </div>
        <AdsEditor />
      </section>

      {/* Pages */}
      <div className="grid gap-5 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Page «{NB}À propos{NB}»</CardTitle>
            <CardDescription>Votre histoire, votre savoir-faire.</CardDescription>
          </CardHeader>
          <CardContent>
            <Field>
              <FieldLabel htmlFor="ap-about" className="sr-only">Texte de la page À propos</FieldLabel>
              <Textarea id="ap-about" rows={6} value={about} onChange={(e) => setAbout(e.target.value)} />
            </Field>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>Page «{NB}Contact{NB}»</CardTitle>
            <CardDescription>Affichée aussi en bas de chaque page.</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-4">
            <Field>
              <FieldLabel htmlFor="ap-phone">Téléphone et WhatsApp</FieldLabel>
              <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                <InputGroupAddon><InputGroupText>+{getCountry().dial}</InputGroupText></InputGroupAddon>
                <InputGroupInput id="ap-phone" type="tel" className="tabular" value={phone} onChange={(e) => setPhone(e.target.value)} />
              </InputGroup>
            </Field>
            <Field>
              <FieldLabel htmlFor="ap-address">Adresse</FieldLabel>
              <Input id="ap-address" value={address} onChange={(e) => setAddress(e.target.value)} />
            </Field>
            <Field>
              <FieldLabel htmlFor="ap-hours">Horaires</FieldLabel>
              <Input id="ap-hours" value={hours} onChange={(e) => setHours(e.target.value)} />
            </Field>
          </CardContent>
        </Card>
      </div>

      {/* Adresse web */}
      <Card>
        <CardHeader>
          <CardTitle>Adresse web</CardTitle>
          <CardDescription>L’adresse à partager avec vos clients.</CardDescription>
        </CardHeader>
        <CardContent className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-2">
          <Field>
            <FieldLabel htmlFor="ap-slug">Adresse Butiki</FieldLabel>
            <InputGroup className="h-11 rounded-lg bg-card md:h-9">
              <InputGroupInput id="ap-slug" defaultValue={slug} />
              <InputGroupAddon align="inline-end"><InputGroupText>.butiki.ci</InputGroupText></InputGroupAddon>
            </InputGroup>
            <FieldDescription>Incluse dans toutes les offres.</FieldDescription>
          </Field>
          <div className="flex flex-col gap-2 rounded-xl bg-muted/60 p-4">
            <span className="flex flex-wrap items-center gap-2 text-sm font-medium">
              <HugeiconsIcon icon={Globe02Icon} strokeWidth={2} className="size-4" />
              Votre propre nom de domaine
              <Badge variant="neutral"><HugeiconsIcon icon={LockIcon} strokeWidth={2} />Offres Pro et Business</Badge>
            </span>
            <span className="text-sm text-muted-foreground">Par exemple maboutique.ci. Nous vous guidons pour le relier, le certificat de sécurité est automatique.</span>
            <Button asChild variant="outline" size="sm" className="mt-1 self-start">
              <a href="#/offres">Voir les offres</a>
            </Button>
          </div>
        </CardContent>
      </Card>

      <div className="flex justify-end">
        <Button
          onClick={() => {
            setProto({ tagline: tagline.trim() || proto.tagline })
            toast.success("Apparence enregistrée", { description: "Votre boutique est à jour." })
          }}
        >
          Enregistrer
        </Button>
      </div>

      <Dialog open={unpublish} onOpenChange={setUnpublish}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Dépublier la boutique{" "}?</DialogTitle>
            <DialogDescription>Vos clients verront «{NB}Ouvre bientôt{NB}» et ne pourront plus commander. Vos produits et vos commandes sont conservés.</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild><Button variant="outline">Garder en ligne</Button></DialogClose>
            <Button
              variant="destructive"
              onClick={() => {
                setProto({ published: false })
                setUnpublish(false)
                toast("Boutique dépubliée", { description: "Republiez-la quand vous voulez." })
              }}
            >
              Dépublier
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
