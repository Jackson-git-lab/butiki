import { useMemo, useState, type KeyboardEvent } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Cancel01Icon, Delete02Icon, EyeIcon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Switch } from "../../src/components/ui/switch"
import { Textarea } from "../../src/components/ui/textarea"
import { ImageUploader, type UploadedImage } from "../../src/components/image-uploader"
import { PageHeader, Price } from "../../src/components/commerce"
import { cn, parseAmount } from "../../src/lib/utils"
import { products, type ProductOption } from "../data"
import { ExampleNotice } from "./shared"
import { NotFoundPage } from "./todo"
import { getCountry } from "../../src/lib/countries"

const NB = " "
const group = new Intl.NumberFormat("fr-FR")
const DESC_MAX = 1000
const OPTION_SUGGESTIONS = ["Taille", "Coloris", "Pointure", "Contenance", "Matière"]

function MoneyInput({ id, value, onChange, invalid, label }: { id: string; value: number | null; onChange: (v: number | null) => void; invalid?: boolean; label?: string }) {
  return (
    <InputGroup className="h-11 rounded-lg bg-card md:h-9">
      <InputGroupInput
        id={id}
        inputMode="numeric"
        autoComplete="off"
        aria-label={label}
        aria-invalid={invalid || undefined}
        className="tabular"
        value={value == null ? "" : group.format(value)}
        onChange={(e) => onChange(parseAmount(e.target.value))}
      />
      <InputGroupAddon align="inline-end">
        <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
      </InputGroupAddon>
    </InputGroup>
  )
}

const digitsOnly = (v: string) => v.replace(/\D+/g, "")

/** Saisie de valeurs en étiquettes : Entrée ou virgule pour ajouter, retour arrière pour retirer la dernière. */
function ValuesInput({ id, values, onChange, optionName }: { id: string; values: string[]; onChange: (v: string[]) => void; optionName: string }) {
  const [draft, setDraft] = useState("")
  const commit = () => {
    const v = draft.trim().replace(/,$/, "")
    if (v && !values.some((x) => x.toLowerCase() === v.toLowerCase())) onChange([...values, v])
    setDraft("")
  }
  const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter" || e.key === ",") {
      e.preventDefault()
      commit()
    } else if (e.key === "Backspace" && !draft && values.length) {
      onChange(values.slice(0, -1))
    }
  }
  return (
    <div className="flex min-h-11 flex-wrap items-center gap-1.5 rounded-lg border border-input bg-card px-2 py-1.5 focus-within:border-ring focus-within:ring-[3px] focus-within:ring-ring/50 md:min-h-9">
      {values.map((v) => (
        <span key={v} className="inline-flex h-7 items-center gap-1 rounded-md bg-secondary pr-1 pl-2.5 text-sm">
          {v}
          <button
            type="button"
            onClick={() => onChange(values.filter((x) => x !== v))}
            aria-label={`Retirer ${v}`}
            className="grid size-6 place-items-center rounded text-muted-foreground hover:bg-foreground/10 hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
          >
            <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2.2} className="size-3.5" />
          </button>
        </span>
      ))}
      <input
        id={id}
        value={draft}
        onChange={(e) => setDraft(e.target.value)}
        onKeyDown={onKeyDown}
        onBlur={commit}
        enterKeyHint="done"
        placeholder={values.length ? "Ajouter" : optionName === "Taille" ? `Ex.${NB}: S, M, L` : `Ex.${NB}: Rouge, Bleu`}
        className="h-7 min-w-24 flex-1 bg-transparent px-1 text-base outline-none placeholder:text-muted-foreground md:text-sm"
      />
    </div>
  )
}

/** Toutes les combinaisons d'options remplies : Taille × Coloris → « M · Bordeaux »… */
function cartesian(options: ProductOption[]): string[] {
  const filled = options.filter((o) => o.name.trim() && o.values.length)
  if (!filled.length) return []
  return filled.reduce<string[][]>((acc, o) => acc.flatMap((a) => o.values.map((v) => [...a, v])), [[]]).map((c) => c.join(" · "))
}

type Variant = { price: number | null; stock: string }

export function ProductEditPage({ id }: { id?: string }) {
  const existing = id ? products.find((p) => p.id === id) : undefined
  if (id && !existing) return <NotFoundPage />
  return <ProductForm key={id ?? "nouveau"} product={existing} />
}

function ProductForm({ product }: { product?: (typeof products)[number] }) {
  const [name, setName] = useState(product?.name ?? "")
  const [description, setDescription] = useState(product?.description ?? "")
  const [images, setImages] = useState<UploadedImage[]>(() => (product?.images ?? []).map((im, i) => ({ id: `${product!.id}-${i}`, src: im.src, name: im.alt })))
  const [price, setPrice] = useState<number | null>(product?.price ?? null)
  const [compare, setCompare] = useState<number | null>(product?.compareAt ?? null)
  const [visibility, setVisibility] = useState(product?.status ?? "actif")
  const [category, setCategory] = useState(product?.category ?? "")
  const [hasOptions, setHasOptions] = useState((product?.options.length ?? 0) > 0)
  const [options, setOptions] = useState<ProductOption[]>(product?.options.length ? product.options : [{ name: "Taille", values: [] }])
  // Stock d'exemple réparti entre les variantes, pour que le total reste celui du produit.
  const [variants, setVariants] = useState<Record<string, Variant>>(() => {
    const keys = cartesian(product?.options ?? [])
    const total = product?.stock ?? 0
    return Object.fromEntries(keys.map((k, i) => [k, { price: null, stock: String(Math.floor(total / keys.length) + (i < total % keys.length ? 1 : 0)) }]))
  })
  const [track, setTrack] = useState(true)
  const [stock, setStock] = useState(String(product?.stock ?? 0))
  const [alertAt, setAlertAt] = useState("3")
  const [details, setDetails] = useState(product?.details.length ? product.details : [{ label: "", value: "" }])
  const [tried, setTried] = useState(false)

  const nameMissing = tried && name.trim() === ""
  const priceMissing = tried && price == null
  const compareInvalid = compare != null && price != null && compare <= price

  /** Toutes les combinaisons d'options : Taille × Coloris → « M · Bordeaux »… */
  const combos = useMemo(() => {
    if (!hasOptions) return []
    return cartesian(options)
  }, [hasOptions, options])
  const variantOf = (k: string): Variant => variants[k] ?? { price: null, stock: "0" }
  const setVariant = (k: string, patch: Partial<Variant>) => setVariants((v) => ({ ...v, [k]: { ...variantOf(k), ...patch } }))
  const totalStock = hasOptions && combos.length ? combos.reduce((s, k) => s + Number(variantOf(k).stock || 0), 0) : Number(stock || 0)

  return (
    <form
      className="flex flex-col gap-5"
      noValidate
      onSubmit={(e) => {
        e.preventDefault()
        setTried(true)
        if (name.trim() === "" || price == null || compareInvalid) {
          toast.error("Le produit n’est pas enregistré", { description: "Corrigez les champs signalés en rouge." })
          return
        }
        toast.success(product ? "Modifications enregistrées" : "Produit enregistré", { description: "Il est visible dans votre boutique." })
        window.location.hash = "/produits"
      }}
    >
      <ExampleNotice />
      <PageHeader
        back={{ href: "#/produits", label: "Retour aux produits" }}
        title={product ? product.name : "Ajouter un produit"}
        meta={product && (visibility === "actif" ? <Badge variant="success">En vente</Badge> : <Badge variant="neutral">Brouillon</Badge>)}
        actions={
          product && (
            <Button variant="outline" asChild>
              <a href={`#/boutique/produit/${product.id}`}>
                <HugeiconsIcon icon={EyeIcon} strokeWidth={2} />
                Voir comme un client
              </a>
            </Button>
          )
        }
      />

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_300px]">
        <div className="flex min-w-0 flex-col gap-5">
          {/* Nom et description */}
          <Card>
            <CardContent>
              <FieldGroup className="gap-5">
                <Field data-invalid={nameMissing || undefined}>
                  <FieldLabel htmlFor="name">Nom du produit</FieldLabel>
                  <Input id="name" value={name} onChange={(e) => setName(e.target.value)} placeholder={`Ex.${NB}: Sac cabas en pagne`} aria-invalid={nameMissing || undefined} />
                  {nameMissing && <FieldError>Donnez un nom à votre produit{NB}: c’est ce que vos clients chercheront.</FieldError>}
                </Field>
                <Field>
                  <FieldLabel htmlFor="desc">Description</FieldLabel>
                  <Textarea
                    id="desc"
                    rows={6}
                    maxLength={DESC_MAX}
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    placeholder="Ce qui rend ce produit unique, la matière, les tailles, l’entretien…"
                  />
                  <FieldDescription className="flex justify-between gap-3">
                    <span>Décrivez le produit comme si vous parliez à un client en boutique.</span>
                    <span className="shrink-0 tabular">{description.length} / {DESC_MAX}</span>
                  </FieldDescription>
                </Field>
              </FieldGroup>
            </CardContent>
          </Card>

          {/* Photos */}
          <Card>
            <CardHeader>
              <CardTitle>Photos</CardTitle>
              <CardDescription>Montrez le produit sous plusieurs angles, en détail et porté si possible.</CardDescription>
            </CardHeader>
            <CardContent>
              <ImageUploader value={images} onChange={setImages} />
            </CardContent>
          </Card>

          {/* Prix */}
          <Card>
            <CardHeader>
              <CardTitle>Prix</CardTitle>
            </CardHeader>
            <CardContent>
              <div className="grid gap-5 sm:grid-cols-2">
                <Field data-invalid={priceMissing || undefined}>
                  <FieldLabel htmlFor="price">Prix</FieldLabel>
                  <MoneyInput id="price" value={price} onChange={setPrice} invalid={priceMissing} />
                  {priceMissing ? <FieldError>Indiquez le prix payé par le client.</FieldError> : <FieldDescription>Le prix payé par le client.</FieldDescription>}
                </Field>
                <Field data-invalid={compareInvalid || undefined}>
                  <FieldLabel htmlFor="compare">Prix avant réduction</FieldLabel>
                  <MoneyInput id="compare" value={compare} onChange={setCompare} invalid={compareInvalid} />
                  {compareInvalid ? (
                    <FieldError>Il doit être plus élevé que le prix, sinon la réduction n’apparaît pas.</FieldError>
                  ) : (
                    <FieldDescription>Facultatif. Affiché barré.</FieldDescription>
                  )}
                </Field>
              </div>
            </CardContent>
          </Card>

          {/* Options et variantes */}
          <Card>
            <CardHeader>
              <CardTitle>Options</CardTitle>
              <CardDescription>Taille, coloris… Le client choisira avant d’ajouter au panier.</CardDescription>
              <CardAction>
                <Switch checked={hasOptions} onCheckedChange={setHasOptions} aria-label="Ce produit a des options" />
              </CardAction>
            </CardHeader>
            {hasOptions && (
              <CardContent className="flex flex-col gap-5">
                <datalist id="option-names">
                  {OPTION_SUGGESTIONS.map((s) => <option key={s} value={s} />)}
                </datalist>
                {options.map((opt, oi) => (
                  <div key={oi} className="flex flex-col gap-3 rounded-xl bg-muted/50 p-3.5">
                    <div className="flex items-end gap-2">
                      <Field className="flex-1">
                        <FieldLabel htmlFor={`opt-name-${oi}`}>Nom de l’option</FieldLabel>
                        <Input
                          id={`opt-name-${oi}`}
                          list="option-names"
                          value={opt.name}
                          onChange={(e) => setOptions((os) => os.map((o, i) => (i === oi ? { ...o, name: e.target.value } : o)))}
                        />
                      </Field>
                      <Button
                        type="button"
                        variant="ghost"
                        size="icon"
                        className="size-11 shrink-0 md:size-9"
                        aria-label={`Supprimer l’option ${opt.name || oi + 1}`}
                        onClick={() => setOptions((os) => (os.length === 1 ? [{ name: "", values: [] }] : os.filter((_, i) => i !== oi)))}
                      >
                        <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                      </Button>
                    </div>
                    <Field>
                      <FieldLabel htmlFor={`opt-values-${oi}`}>Valeurs</FieldLabel>
                      <ValuesInput
                        id={`opt-values-${oi}`}
                        optionName={opt.name}
                        values={opt.values}
                        onChange={(values) => setOptions((os) => os.map((o, i) => (i === oi ? { ...o, values } : o)))}
                      />
                      <FieldDescription>Validez chaque valeur avec Entrée ou une virgule.</FieldDescription>
                    </Field>
                  </div>
                ))}
                {options.length < 3 && (
                  <Button type="button" variant="outline" className="self-start" onClick={() => setOptions((os) => [...os, { name: "", values: [] }])}>
                    <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                    Ajouter une option
                  </Button>
                )}

                {combos.length > 0 && (
                  <div className="flex flex-col gap-2">
                    <p className="text-sm font-medium tabular">
                      {combos.length} variante{combos.length > 1 ? "s" : ""}
                      <span className="font-normal text-muted-foreground">. Prix vide{NB}: prix du produit.</span>
                    </p>
                    <ul className="overflow-hidden rounded-xl bg-card shadow-card">
                      {combos.map((k, i) => (
                        <li key={k} className="grid grid-cols-[minmax(0,1fr)_7.5rem_5rem] items-center gap-2 border-b border-border/70 px-3 py-2 last:border-0 sm:grid-cols-[minmax(0,1fr)_10rem_6rem]">
                          <span className="truncate text-sm font-medium">{k}</span>
                          <MoneyInput id={`v-price-${i}`} label={`Prix pour ${k}`} value={variantOf(k).price} onChange={(v) => setVariant(k, { price: v })} />
                          <Input
                            id={`v-stock-${i}`}
                            aria-label={`Stock pour ${k}`}
                            inputMode="numeric"
                            className="tabular"
                            value={variantOf(k).stock}
                            onChange={(e) => setVariant(k, { stock: digitsOnly(e.target.value) })}
                          />
                        </li>
                      ))}
                    </ul>
                    <p className="text-xs text-muted-foreground">Colonnes{NB}: variante, prix, quantité en stock.</p>
                  </div>
                )}
              </CardContent>
            )}
          </Card>

          {/* Caractéristiques */}
          <Card>
            <CardHeader>
              <CardTitle>Caractéristiques</CardTitle>
              <CardDescription>Affichées en tableau sur la page produit{NB}: matière, dimensions, origine…</CardDescription>
            </CardHeader>
            <CardContent className="flex flex-col gap-3">
              {details.map((d, i) => (
                <div key={i} className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)_auto] items-center gap-2">
                  <Input
                    aria-label={`Caractéristique ${i + 1}`}
                    placeholder="Matière"
                    value={d.label}
                    onChange={(e) => setDetails((ds) => ds.map((x, j) => (j === i ? { ...x, label: e.target.value } : x)))}
                  />
                  <Input
                    aria-label={`Valeur de la caractéristique ${i + 1}`}
                    placeholder={`100${NB}% coton`}
                    value={d.value}
                    onChange={(e) => setDetails((ds) => ds.map((x, j) => (j === i ? { ...x, value: e.target.value } : x)))}
                  />
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="size-11 md:size-9"
                    aria-label={`Supprimer la caractéristique ${d.label || i + 1}`}
                    onClick={() => setDetails((ds) => (ds.length === 1 ? [{ label: "", value: "" }] : ds.filter((_, j) => j !== i)))}
                  >
                    <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                  </Button>
                </div>
              ))}
              {details.length < 10 && (
                <Button type="button" variant="outline" className="self-start" onClick={() => setDetails((ds) => [...ds, { label: "", value: "" }])}>
                  <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                  Ajouter une caractéristique
                </Button>
              )}
            </CardContent>
          </Card>

          {/* Stock */}
          <Card>
            <CardHeader>
              <CardTitle>Stock</CardTitle>
              <CardAction>
                <Switch id="track" checked={track} onCheckedChange={setTrack} aria-label="Suivre le stock" />
              </CardAction>
              <CardDescription>
                {track ? `Le produit s’affiche «${NB}Épuisé${NB}» à zéro.` : `Le stock n’est pas suivi${NB}: le produit reste toujours disponible.`}
              </CardDescription>
            </CardHeader>
            {track && (
              <CardContent>
                <div className="grid gap-5 sm:grid-cols-2">
                  {hasOptions && combos.length ? (
                    <div className="flex flex-col gap-1">
                      <span className="text-sm font-medium">Quantité totale</span>
                      <span className="text-2xl font-semibold tabular">{totalStock}</span>
                      <span className="text-xs text-muted-foreground">Somme des variantes, à régler dans Options.</span>
                    </div>
                  ) : (
                    <Field>
                      <FieldLabel htmlFor="qty">Quantité disponible</FieldLabel>
                      <Input id="qty" inputMode="numeric" className="tabular" value={stock} onChange={(e) => setStock(digitsOnly(e.target.value))} />
                    </Field>
                  )}
                  <Field>
                    <FieldLabel htmlFor="alert">Me prévenir sous</FieldLabel>
                    <Input id="alert" inputMode="numeric" className="tabular" value={alertAt} onChange={(e) => setAlertAt(digitsOnly(e.target.value))} />
                  </Field>
                </div>
              </CardContent>
            )}
          </Card>
        </div>

        {/* Colonne de droite */}
        <div className="flex flex-col gap-5">
          <Card>
            <CardHeader>
              <CardTitle>Visibilité</CardTitle>
            </CardHeader>
            <CardContent>
              <Select value={visibility} onValueChange={(v) => setVisibility(v as "actif" | "brouillon")}>
                <SelectTrigger className="w-full" aria-label="Visibilité du produit">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="actif">En vente</SelectItem>
                  <SelectItem value="brouillon">Brouillon</SelectItem>
                </SelectContent>
              </Select>
            </CardContent>
          </Card>
          <Card>
            <CardHeader>
              <CardTitle>Catégorie</CardTitle>
            </CardHeader>
            <CardContent>
              <Select value={category} onValueChange={setCategory}>
                <SelectTrigger className="w-full" aria-label="Catégorie">
                  <SelectValue placeholder="Choisir une catégorie" />
                </SelectTrigger>
                <SelectContent>
                  {["Mode", "Bijoux", "Beauté", "Alimentation", "Artisanat"].map((c) => (
                    <SelectItem key={c} value={c}>{c}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </CardContent>
          </Card>
          {/* Aperçu de la carte produit telle qu'elle apparaît dans la boutique */}
          <Card className="gap-3">
            <CardHeader>
              <CardTitle>Aperçu dans la boutique</CardTitle>
            </CardHeader>
            <CardContent>
              <div className="overflow-hidden rounded-xl bg-background">
                {images[0] ? (
                  <img src={images[0].src} alt="" className="aspect-square w-full object-cover" />
                ) : (
                  <div className="grid aspect-square w-full place-items-center bg-muted text-sm text-muted-foreground">Pas encore de photo</div>
                )}
                <div className="flex flex-col gap-0.5 p-3">
                  <span className={cn("truncate text-sm font-medium", !name && "text-muted-foreground")}>{name || "Nom du produit"}</span>
                  {price != null ? <Price amount={price} compareAt={compare ?? undefined} className="text-sm" /> : <span className="text-sm text-muted-foreground">Prix</span>}
                </div>
              </div>
              {images.length > 1 && (
                <p className="mt-2 text-xs text-muted-foreground tabular">
                  + {images.length - 1} autre{images.length > 2 ? "s" : ""} photo{images.length > 2 ? "s" : ""} dans la galerie
                </p>
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      {/* Barre d'enregistrement : collée en bas sur mobile, au-dessus des onglets */}
      <div className="sticky bottom-[calc(3.5rem+env(safe-area-inset-bottom)+0.75rem)] z-20 flex justify-end gap-2 rounded-2xl bg-card/85 p-2 shadow-pop backdrop-blur-xl md:static md:bg-transparent md:p-0 md:shadow-none md:backdrop-blur-none">
        <Button type="button" variant="ghost" asChild className="flex-1 md:flex-none">
          <a href="#/produits">Annuler</a>
        </Button>
        <Button type="submit" className="flex-1 md:flex-none">Enregistrer</Button>
      </div>
    </form>
  )
}
