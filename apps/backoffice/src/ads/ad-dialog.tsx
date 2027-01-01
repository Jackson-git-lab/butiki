import { Button } from "@butiki/ui/components/ui/button"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@butiki/ui/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { Label } from "@butiki/ui/components/ui/label"
import { RadioGroup, RadioGroupItem } from "@butiki/ui/components/ui/radio-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@butiki/ui/components/ui/select"
import { Switch } from "@butiki/ui/components/ui/switch"
import { useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { ImageField } from "../media/image-field"
import { createAd, problemCode, updateAd, type Ad, type AdKind, type AdRequest } from "./ads-api"

export type Target = { id: string; name: string }

type Props = {
  shopId: string
  /** Publicité à modifier, ou nature de celle à créer. */
  ad: Ad | { kind: AdKind }
  categories: Target[]
  products: Target[]
  onClose: () => void
  /** La publicité est enregistrée, ou la liste a changé entre-temps : la recharger. */
  onChanged: (conflict: boolean) => void
}

/** « CATEGORY:uuid » dans la liste déroulante : le type de page et son identifiant. */
const targetValue = (type?: string, id?: string) => (id ? `${type}:${id}` : (type ?? "COLLECTION"))

/** Création et modification d'une bannière ou d'un emplacement. */
export function AdDialog({ shopId, ad, categories, products, onClose, onChanged }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.ads.form" })
  const { t: tAds } = useTranslation(undefined, { keyPrefix: "backoffice.ads" })
  const current = "id" in ad ? ad : null
  const slide = ad.kind === "SLIDE"
  const [mediaId, setMediaId] = useState(current?.mediaId)
  const [imageUrl, setImageUrl] = useState(current?.imageUrl ?? null)
  const [title, setTitle] = useState(current?.title ?? "")
  const [body, setBody] = useState(current?.body ?? "")
  const [cta, setCta] = useState(current?.cta ?? "")
  const [terms, setTerms] = useState(current?.terms ?? "")
  const [tone, setTone] = useState<"DARK" | "LIGHT">(current?.tone ?? (slide ? "DARK" : "LIGHT"))
  const [target, setTarget] = useState(targetValue(current?.targetType, current?.targetId))
  const [endsOn, setEndsOn] = useState(current?.endsOn ?? "")
  const [active, setActive] = useState(current?.active ?? true)
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const options = [
    { value: "COLLECTION", label: t("allProducts") },
    { value: "SALES", label: t("sales") },
    ...categories.map((c) => ({ value: `CATEGORY:${c.id}`, label: t("category", { name: c.name }) })),
    ...products.map((p) => ({ value: `PRODUCT:${p.id}`, label: t("product", { name: p.name }) })),
  ]
  if (!options.some((o) => o.value === target)) options.push({ value: target, label: t("currentTarget") })

  async function submit(e: FormEvent) {
    e.preventDefault()
    setTried(true)
    setError(null)
    if (!mediaId || !imageUrl || !title.trim()) return
    const [targetType, targetId] = target.split(":") as [AdRequest["targetType"], string?]
    const request: AdRequest = {
      kind: ad.kind,
      mediaId,
      title,
      body,
      cta: slide ? cta : undefined,
      terms: slide ? terms : undefined,
      tone,
      targetType,
      targetId,
      active,
      endsOn: slide && endsOn ? endsOn : undefined,
    }
    setBusy(true)
    try {
      if (current) await updateAd(shopId, current.id!, current.version ?? 0, request)
      else await createAd(shopId, request)
      onChanged(false)
    } catch (err) {
      const code = problemCode(err)
      if (code === "ad.conflict" || code === "ad.not-found") onChanged(true)
      else if (code === "ad.invalid") setError(t("refused"))
      else setError(tAds(code === "ad.limit-reached" ? "errors.limit" : "errors.generic"))
    } finally {
      setBusy(false)
    }
  }

  const heading = current ? (slide ? "editSlide" : "editTile") : slide ? "newSlide" : "newTile"
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90svh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{t(heading)}</DialogTitle>
          <DialogDescription>{t(slide ? "slideHint" : "tileHint")}</DialogDescription>
        </DialogHeader>
        <form onSubmit={submit} noValidate className="flex flex-col gap-4">
          <FieldGroup>
            <Field>
              <FieldLabel htmlFor="ad-image">{t("image")}</FieldLabel>
              <ImageField
                id="ad-image"
                shopId={shopId}
                value={imageUrl}
                onUploaded={setMediaId}
                onChange={setImageUrl}
                previewClassName="h-20 w-36"
              />
              {tried && !imageUrl && <FieldError>{t("missingImage")}</FieldError>}
            </Field>
            <Field>
              <FieldLabel htmlFor="ad-title">{t("title")}</FieldLabel>
              <Input id="ad-title" maxLength={50} value={title} onChange={(e) => setTitle(e.target.value)} />
              {tried && !title.trim() && <FieldError>{t("missingTitle")}</FieldError>}
            </Field>
            <Field>
              <FieldLabel htmlFor="ad-body">{t("body")}</FieldLabel>
              <Input id="ad-body" maxLength={90} value={body} onChange={(e) => setBody(e.target.value)} />
            </Field>
            {slide && (
              <Field>
                <FieldLabel htmlFor="ad-cta">{t("cta")}</FieldLabel>
                <Input id="ad-cta" maxLength={24} value={cta} onChange={(e) => setCta(e.target.value)} />
              </Field>
            )}
            <Field>
              <FieldLabel htmlFor="ad-target">{t("target")}</FieldLabel>
              <Select value={target} onValueChange={setTarget}>
                <SelectTrigger id="ad-target" className="h-11 w-full md:h-9">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {options.map((o) => (
                    <SelectItem key={o.value} value={o.value}>
                      {o.label}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Field>
            <fieldset className="flex flex-col gap-2">
              <legend className="mb-2 text-sm font-medium">{t("tone")}</legend>
              <RadioGroup value={tone} onValueChange={(v: string) => setTone(v as "DARK" | "LIGHT")}>
                <Label htmlFor="ad-dark" className="flex min-h-11 items-center gap-2 font-normal">
                  <RadioGroupItem id="ad-dark" value="DARK" />
                  {t("toneDark")}
                </Label>
                <Label htmlFor="ad-light" className="flex min-h-11 items-center gap-2 font-normal">
                  <RadioGroupItem id="ad-light" value="LIGHT" />
                  {t("toneLight")}
                </Label>
              </RadioGroup>
            </fieldset>
            {slide && (
              <Field>
                <FieldLabel htmlFor="ad-terms">{t("terms")}</FieldLabel>
                <Input id="ad-terms" maxLength={140} value={terms} onChange={(e) => setTerms(e.target.value)} />
                <FieldDescription>{t("termsHint")}</FieldDescription>
              </Field>
            )}
            {slide && (
              <Field>
                <FieldLabel htmlFor="ad-ends">{t("endsOn")}</FieldLabel>
                <Input id="ad-ends" type="date" value={endsOn} onChange={(e) => setEndsOn(e.target.value)} />
                <FieldDescription>{t("endsOnHint")}</FieldDescription>
              </Field>
            )}
            <div className="flex min-h-11 items-center justify-between gap-3">
              <Label htmlFor="ad-active">{t("active")}</Label>
              <Switch id="ad-active" checked={active} onCheckedChange={setActive} />
            </div>
          </FieldGroup>
          {error && (
            <p role="alert" className="text-sm text-danger">
              {error}
            </p>
          )}
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="outline">
                {t("cancel")}
              </Button>
            </DialogClose>
            <Button type="submit" disabled={busy}>
              {t("save")}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
