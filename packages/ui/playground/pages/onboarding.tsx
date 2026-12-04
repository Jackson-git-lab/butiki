import { useEffect, useMemo, useRef, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  ArrowLeft01Icon,
  CheckmarkCircle02Icon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  ImageAdd01Icon,
  SmartPhone01Icon,
  Store01Icon,
  Alert02Icon,
} from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Field, FieldDescription, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Label } from "../../src/components/ui/label"
import { Progress } from "../../src/components/ui/progress"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Switch } from "../../src/components/ui/switch"
import { Logo } from "../../src/components/logo"
import { cn, formatFCFA, parseAmount } from "../../src/lib/utils"
import { TRIAL_DAYS } from "../data"
import { setProto, useProto, type Session } from "../store"
import { AuthChoice, AuthLayout, Consent, phoneTaken } from "./auth"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { COUNTRIES, examplePhone, formatPhone, getCountry, intlPhone, phoneDigits, phoneError } from "../../src/lib/countries"

const NB = " "
const TOTAL = 8
const group = new Intl.NumberFormat("fr-FR")

const CATEGORIES = ["Mode et beauté", "Alimentation", "Artisanat", "Électronique et téléphonie", "Maison et décoration", "Autre"]
export const TEMPLATES = [
  { id: "mode", name: "Élégance", desc: "Mode, beauté, bijoux. Grandes photos, typographie de magazine." },
  { id: "alimentation", name: "Marché", desc: "Alimentation, épicerie. Recherche en avant, ajout au panier en un geste." },
  { id: "general", name: "Galerie", desc: "Maison, artisanat, tout produit. Lumineux, en mosaïque." },
]
export const COLORS = ["#3a2fa8", "#0f766e", "#b45309", "#be123c", "#1d1d1f", "#7c3aed"]
export const COLOR_NAMES = ["Indigo", "Vert canard", "Ambre", "Rouge grenat", "Noir", "Violet"]

/** Adresse de boutique proposée à partir du nom : minuscules, sans accents ni espaces. */
function slugify(name: string) {
  return name
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 30)
}

/** Prototype : quelques adresses déjà prises pour montrer le cas. */
const TAKEN = new Set(["boutique", "test", "chez-awa", "shop"])

function Choice({ id, value, title, desc, children }: { id: string; value: string; title: string; desc?: string; children?: ReactNode }) {
  return (
    <Label
      htmlFor={id}
      className="flex cursor-pointer items-center gap-3 rounded-xl bg-card p-4 font-normal shadow-card transition-shadow has-[[data-state=checked]]:shadow-[0_0_0_2px_var(--primary)]"
    >
      <RadioGroupItem value={value} id={id} />
      <span className="flex min-w-0 flex-1 flex-col gap-0.5">
        <span className="text-[15px] font-medium">{title}</span>
        {desc && <span className="text-[13px] text-muted-foreground">{desc}</span>}
      </span>
      {children}
    </Label>
  )
}

export function TemplatePreview({ id, color }: { id: string; color: string }) {
  return (
    <span aria-hidden className="flex h-16 w-12 shrink-0 flex-col gap-1 overflow-hidden rounded-md bg-background p-1 shadow-[inset_0_0_0_1px_var(--border)]">
      <span className="h-1.5 w-6 rounded-full" style={{ background: color }} />
      {id === "mode" && <span className="flex-1 rounded-sm bg-muted-foreground/25" />}
      {id === "alimentation" && [0, 1, 2, 3].map((i) => <span key={i} className="h-2 rounded-sm bg-muted-foreground/25" />)}
      {id === "general" && (
        <span className="grid flex-1 grid-cols-2 gap-1">
          {[0, 1, 2, 3].map((i) => <span key={i} className="rounded-sm bg-muted-foreground/25" />)}
        </span>
      )}
    </span>
  )
}

export function OnboardingPage() {
  const proto = useProto()
  // Comme sur Shopify : d'abord le compte (Google, e-mail ou téléphone), puis les questions sur la boutique.
  const [account, setAccount] = useState<Session | null>(null)
  const [step, setStep] = useState(1)
  const [tried, setTried] = useState(false)
  const [phone, setPhone] = useState("")
  const [code, setCode] = useState("")
  const [resendIn, setResendIn] = useState(30)
  const [name, setName] = useState("")
  const [slug, setSlug] = useState("")
  const [slugEdited, setSlugEdited] = useState(false)
  const [category, setCategory] = useState("")
  const [template, setTemplate] = useState("general")
  const [color, setColor] = useState(COLORS[0]!)
  const [logo, setLogo] = useState<string | null>(null)
  const [productName, setProductName] = useState("")
  const [productPrice, setProductPrice] = useState<number | null>(null)
  const [productPhoto, setProductPhoto] = useState<string | null>(null)
  const [cod, setCod] = useState(false)
  const headingRef = useRef<HTMLHeadingElement>(null)

  const finalSlug = slugEdited ? slugify(slug) : slugify(name)
  const slugTaken = TAKEN.has(finalSlug)

  const errors: Record<number, string | null> = useMemo(
    () => ({
      1: phoneError(phone) ?? (phoneTaken(phone) ? "Ce numéro est déjà lié à une boutique Butiki. Un numéro ne peut ouvrir qu’un seul essai gratuit." : null),
      2: code.replace(/\D/g, "").length !== 6 ? "Saisissez les 6 chiffres reçus par SMS." : code === "000000" ? "Code incorrect. Vérifiez le SMS ou demandez un nouveau code." : null,
      3: name.trim().length < 2 ? "Donnez un nom à votre boutique." : finalSlug.length < 3 ? "L’adresse doit compter au moins 3 lettres ou chiffres." : slugTaken ? "Cette adresse est déjà prise : modifiez-la." : null,
      4: !category ? "Choisissez la catégorie qui vous correspond le mieux." : null,
      5: null,
      6: null,
      7: productName.trim().length < 2 ? "Donnez un nom à votre produit." : productPrice == null ? "Indiquez le prix du produit." : null,
      8: null,
    }),
    [phone, proto.country, code, name, finalSlug, slugTaken, category, productName, productPrice],
  )
  const error = tried ? errors[step] : null

  // Compte à rebours du renvoi de code.
  useEffect(() => {
    if (step !== 2 || resendIn <= 0) return
    const t = window.setTimeout(() => setResendIn((s) => s - 1), 1000)
    return () => window.clearTimeout(t)
  }, [step, resendIn])

  // Le titre de chaque étape reçoit le focus : le lecteur d'écran annonce la nouvelle question.
  useEffect(() => {
    headingRef.current?.focus()
    window.scrollTo({ top: 0 })
  }, [step])

  const next = () => {
    if (errors[step]) {
      setTried(true)
      return
    }
    setTried(false)
    if (step === 2 && account) setProto({ session: { ...account, phone, phoneVerified: true } })
    if (step === 8) {
      setProto({ shopName: name.trim(), shopColor: color, cod, template: template as "mode" | "alimentation" | "general" })
    }
    setStep(step + 1)
  }
  const back = () => {
    setTried(false)
    if (step === 3 && account?.provider === "telephone") return setAccount(null)
    setStep(Math.max(1, step - 1))
  }
  const skippable = step === 6

  const titles: Record<number, [string, string]> = {
    1: ["Vérifiez votre numéro", `${account ? `Compte créé avec ${account.provider === "google" ? `Google (${account.email})` : account.email}. ` : ""}Votre numéro protège votre compte et reçoit les alertes de commande. Un numéro ne peut ouvrir qu’un seul essai gratuit.`],
    2: ["Code de vérification", `Saisissez le code envoyé par SMS au ${intlPhone(phone)}.`],
    3: ["Le nom de votre boutique", "C’est le nom que verront vos clients. Vous pourrez le changer plus tard."],
    4: [`Que vendez-vous\u202f?`, "Nous adaptons les suggestions et les exemples à votre activité."],
    5: ["Choisissez un modèle", "La présentation de votre boutique. Vous pourrez en changer à tout moment."],
    6: ["Logo et couleur", "Facultatif. Votre boutique utilisera cette couleur pour ses boutons."],
    7: ["Votre premier produit", "Une photo, un nom et un prix suffisent. Vous ajouterez les autres ensuite."],
    8: ["Comment vos clients paieront", "L’argent de vos ventes arrive directement sur vos propres comptes. Butiki ne le garde jamais."],
  }

  if (!account) {
    return (
      <AuthLayout
        title="Créez votre boutique"
        desc={`Essai gratuit de ${TRIAL_DAYS}\u00a0jours, sans carte bancaire.`}
        foot={<>Déjà une boutique{"\u202f"}? <a href="#/connexion" className="font-medium text-primary-ink underline-offset-2 hover:underline">Se connecter</a></>}
      >
        <AuthChoice
          mode="inscription"
          onSession={(s) => {
            setAccount(s)
            setProto({ session: s })
            // Avec le téléphone, le numéro est déjà vérifié : on passe directement au nom de la boutique.
            if (s.provider === "telephone" && s.phone) {
              setPhone(s.phone)
              setStep(3)
            } else setStep(1)
          }}
        />
        <Consent />
      </AuthLayout>
    )
  }

  if (step > TOTAL) return <Finish name={name.trim()} slug={finalSlug} />

  const [title, desc] = titles[step]!
  return (
    <div className="flex min-h-svh flex-col bg-background">
      <header className="sticky top-0 z-10 border-b border-border/60 bg-background/80 pt-[env(safe-area-inset-top)] backdrop-blur-xl">
        <div className="mx-auto flex h-14 w-full max-w-lg items-center gap-3 px-4">
          {step > 1 ? (
            <Button variant="ghost" size="icon" onClick={back} aria-label="Étape précédente" className="-ml-2 size-10">
              <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-5" />
            </Button>
          ) : (
            <Logo className="h-6" />
          )}
          <span className="ml-auto text-sm text-muted-foreground tabular">Étape {step} sur {TOTAL}</span>
        </div>
        <Progress value={(step / TOTAL) * 100} className="h-1 rounded-none" aria-label={`Étape ${step} sur ${TOTAL}`} />
      </header>

      <main className="mx-auto flex w-full max-w-lg flex-1 flex-col gap-6 px-4 pt-8 pb-36">
        <div className="flex flex-col gap-2">
          <h1 ref={headingRef} tabIndex={-1} className="font-display text-[26px] leading-tight font-semibold tracking-[-0.02em] outline-none">
            {title}
          </h1>
          <p className="text-[15px] text-muted-foreground">{desc}</p>
        </div>

        <form
          id="step-form"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            next()
          }}
          className="flex flex-col gap-5"
        >
          {step === 1 && (
            <>
              <Field>
                <FieldLabel htmlFor="ob-country">Pays de la boutique</FieldLabel>
                <Select value={proto.country} onValueChange={(v: string) => { setProto({ country: v }); setPhone("") }}>
                  <SelectTrigger id="ob-country" className="h-12 w-full text-base"><SelectValue /></SelectTrigger>
                  <SelectContent>
                    {COUNTRIES.map((c) => (
                      <SelectItem key={c.code} value={c.code}>
                        {c.name} <span className="text-muted-foreground tabular">+{c.dial}, {c.currencyLabel}</span>
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                <FieldDescription>Les pays où Wave fonctionne. Il fixe l’indicatif, la devise et les villes de livraison.</FieldDescription>
              </Field>
              <Field data-invalid={!!error || undefined}>
                <FieldLabel htmlFor="ob-phone">Numéro de téléphone</FieldLabel>
                <div className="flex gap-2">
                  <span className="inline-flex h-12 items-center rounded-lg bg-secondary px-3 text-base tabular">+{getCountry().dial}</span>
                  <Input id="ob-phone" type="tel" inputMode="tel" autoComplete="tel-national" placeholder={formatPhone(examplePhone())} className="h-12 text-base tabular" value={formatPhone(phone)} onChange={(e) => setPhone(phoneDigits(e.target.value))} aria-invalid={!!error || undefined} />
                </div>
                {error ? <FieldError>{error}</FieldError> : <FieldDescription>Vous recevrez un code par SMS. Prototype{NB}: un numéro finissant par 0000 simule un numéro déjà utilisé.</FieldDescription>}
              </Field>
            </>
          )}

          {step === 2 && (
            <Field data-invalid={!!error || undefined}>
              <FieldLabel htmlFor="ob-code">Code à 6 chiffres</FieldLabel>
              <Input
                id="ob-code"
                inputMode="numeric"
                autoComplete="one-time-code"
                maxLength={6}
                className="h-14 text-center text-2xl tracking-[0.5em] tabular"
                value={code}
                onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))}
                aria-invalid={!!error || undefined}
              />
              {error && <FieldError>{error}</FieldError>}
              <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
                {resendIn > 0 ? (
                  <span className="text-muted-foreground tabular" aria-live="polite">Renvoyer le code dans {resendIn}{NB}s</span>
                ) : (
                  <Button type="button" variant="link" className="h-auto px-0" onClick={() => setResendIn(30)}>Renvoyer le code</Button>
                )}
                <Button type="button" variant="link" className="h-auto px-0" onClick={() => setResendIn(30)}>Recevoir par WhatsApp</Button>
              </div>
              <FieldDescription>Prototype : saisissez 6 chiffres au choix.</FieldDescription>
            </Field>
          )}

          {step === 3 && (
            <>
              <Field data-invalid={!!(error && name.trim().length < 2) || undefined}>
                <FieldLabel htmlFor="ob-name">Nom de la boutique</FieldLabel>
                <Input id="ob-name" className="h-12 text-base" placeholder="Ex. : Chez Awa" value={name} onChange={(e) => setName(e.target.value)} autoComplete="organization" />
              </Field>
              <Field data-invalid={!!(finalSlug && slugTaken) || !!(error && name.trim().length >= 2) || undefined}>
                <FieldLabel htmlFor="ob-slug">Adresse de la boutique</FieldLabel>
                <InputGroup className="h-12 rounded-lg bg-card">
                  <InputGroupInput
                    id="ob-slug"
                    className="text-base"
                    value={slugEdited ? slug : finalSlug}
                    onChange={(e) => {
                      setSlugEdited(true)
                      setSlug(e.target.value)
                    }}
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    aria-invalid={!!(finalSlug && slugTaken) || undefined}
                  />
                  <InputGroupAddon align="inline-end">
                    <InputGroupText>.butiki.ci</InputGroupText>
                  </InputGroupAddon>
                </InputGroup>
                {finalSlug && !slugTaken && finalSlug.length >= 3 && (
                  <p className="flex items-center gap-1.5 text-sm font-medium text-success" role="status">
                    <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4" />
                    Adresse disponible
                  </p>
                )}
                {error && <FieldError>{error}</FieldError>}
                {!error && slugTaken && <FieldError>Cette adresse est déjà prise{NB}: modifiez-la.</FieldError>}
              </Field>
            </>
          )}

          {step === 4 && (
            <RadioGroup value={category} onValueChange={setCategory} aria-label="Catégorie de la boutique" className="gap-2">
              {CATEGORIES.map((c, i) => (
                <Choice key={c} id={`cat-${i}`} value={c} title={c} />
              ))}
              {error && (
                <p className="flex items-center gap-1.5 text-sm text-danger" role="alert">
                  <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-4" />
                  {error}
                </p>
              )}
            </RadioGroup>
          )}

          {step === 5 && (
            <RadioGroup value={template} onValueChange={setTemplate} aria-label="Modèle de boutique" className="gap-2">
              {TEMPLATES.map((t) => (
                <Choice key={t.id} id={`tpl-${t.id}`} value={t.id} title={t.name} desc={t.desc}>
                  <TemplatePreview id={t.id} color={color} />
                </Choice>
              ))}
            </RadioGroup>
          )}

          {step === 6 && (
            <>
              <Field>
                <FieldLabel htmlFor="ob-logo">Logo</FieldLabel>
                <label htmlFor="ob-logo" className="flex cursor-pointer items-center gap-3 rounded-xl border-[1.5px] border-dashed border-input px-4 py-4 transition-colors hover:bg-muted focus-within:ring-[3px] focus-within:ring-ring/50">
                  <span className="grid size-12 shrink-0 place-items-center rounded-xl bg-muted">
                    <HugeiconsIcon icon={logo ? CheckmarkCircle02Icon : ImageAdd01Icon} strokeWidth={1.8} className={cn("size-5", logo ? "text-success" : "text-primary-ink")} />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-medium">{logo ?? "Choisir une image"}</span>
                    <span className="block text-xs text-muted-foreground">Carré de préférence, JPG ou PNG</span>
                  </span>
                  <input id="ob-logo" type="file" accept="image/*" className="sr-only" onChange={(e) => setLogo(e.target.files?.[0]?.name ?? null)} />
                </label>
              </Field>
              <fieldset className="flex flex-col gap-3">
                <legend className="mb-3 text-sm font-medium">Couleur de la boutique</legend>
                <RadioGroup value={color} onValueChange={setColor} aria-label="Couleur de la boutique" className="flex flex-wrap gap-2.5">
                  {COLORS.map((c, i) => (
                    <Label key={c} htmlFor={`col-${i}`} className="relative grid size-11 cursor-pointer place-items-center rounded-full has-[[data-state=checked]]:ring-2 has-[[data-state=checked]]:ring-ring has-[[data-state=checked]]:ring-offset-2 has-[[data-state=checked]]:ring-offset-background">
                      <RadioGroupItem value={c} id={`col-${i}`} className="sr-only" aria-label={COLOR_NAMES[i]} />
                      <span className="size-9 rounded-full shadow-[inset_0_0_0_1px_rgb(0_0_0/0.1)]" style={{ background: c }} aria-hidden />
                    </Label>
                  ))}
                </RadioGroup>
              </fieldset>
            </>
          )}

          {step === 7 && (
            <>
              <Field>
                <FieldLabel htmlFor="ob-photo">Photo</FieldLabel>
                <label htmlFor="ob-photo" className="flex cursor-pointer flex-col items-center gap-2 rounded-xl border-[1.5px] border-dashed border-input bg-muted/40 px-4 py-8 text-center transition-colors hover:bg-muted focus-within:ring-[3px] focus-within:ring-ring/50">
                  <span className="grid size-11 place-items-center rounded-full bg-card shadow-card">
                    <HugeiconsIcon icon={productPhoto ? CheckmarkCircle02Icon : ImageAdd01Icon} strokeWidth={1.8} className={cn("size-5", productPhoto ? "text-success" : "text-primary-ink")} />
                  </span>
                  <span className="text-sm font-medium">{productPhoto ?? "Prendre ou choisir une photo"}</span>
                  <span className="text-xs text-muted-foreground">Facultatif, mais les produits avec photo se vendent mieux</span>
                  <input id="ob-photo" type="file" accept="image/*" capture="environment" className="sr-only" onChange={(e) => setProductPhoto(e.target.files?.[0]?.name ?? null)} />
                </label>
              </Field>
              <Field data-invalid={!!(error && productName.trim().length < 2) || undefined}>
                <FieldLabel htmlFor="ob-pname">Nom du produit</FieldLabel>
                <Input id="ob-pname" className="h-12 text-base" value={productName} onChange={(e) => setProductName(e.target.value)} aria-invalid={!!(error && productName.trim().length < 2) || undefined} />
              </Field>
              <Field data-invalid={!!(error && productName.trim().length >= 2) || undefined}>
                <FieldLabel htmlFor="ob-price">Prix</FieldLabel>
                <InputGroup className="h-12 rounded-lg bg-card">
                  <InputGroupInput
                    id="ob-price"
                    inputMode="numeric"
                    autoComplete="off"
                    className="text-base tabular"
                    value={productPrice == null ? "" : group.format(productPrice)}
                    onChange={(e) => setProductPrice(parseAmount(e.target.value))}
                    aria-invalid={!!(error && productName.trim().length >= 2) || undefined}
                  />
                  <InputGroupAddon align="inline-end">
                    <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
                  </InputGroupAddon>
                </InputGroup>
              </Field>
              {error && <FieldError>{error}</FieldError>}
            </>
          )}

          {step === 8 && (
            <div className="flex flex-col gap-3">
              {[
                { icon: SmartPhone01Icon, name: "Wave", desc: "À connecter ensuite avec votre compte Wave Business, dans Paiements." },
                { icon: CreditCardIcon, name: "Carte Visa", desc: "À connecter ensuite avec votre compte marchand carte." },
              ].map((m) => (
                <div key={m.name} className="flex items-center gap-3 rounded-xl bg-card p-4 shadow-card">
                  <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-muted">
                    <HugeiconsIcon icon={m.icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block text-[15px] font-medium">{m.name}</span>
                    <span className="block text-[13px] text-muted-foreground">{m.desc}</span>
                  </span>
                </div>
              ))}
              <div className="flex items-center gap-3 rounded-xl bg-card p-4 shadow-card">
                <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-muted">
                  <HugeiconsIcon icon={DeliveryTruck01Icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
                </span>
                <span className="min-w-0 flex-1">
                  <Label htmlFor="ob-cod" className="block text-[15px] font-medium">Paiement à la livraison</Label>
                  <span className="block text-[13px] text-muted-foreground">Le client paie le livreur en espèces. Utilisable tout de suite.</span>
                </span>
                <Switch id="ob-cod" checked={cod} onCheckedChange={setCod} />
              </div>
            </div>
          )}
        </form>
      </main>

      <div className="fixed inset-x-0 bottom-0 border-t border-border/60 bg-background/85 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl">
        <div className="mx-auto flex w-full max-w-lg flex-col gap-2 px-4 py-3">
          <Button type="submit" form="step-form" size="xl" className="w-full">
            {step === 1 ? "Recevoir le code" : step === TOTAL ? "Terminer" : "Continuer"}
          </Button>
          {skippable && (
            <Button type="button" variant="ghost" className="w-full" onClick={() => { setTried(false); setStep(step + 1) }}>
              Passer cette étape
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}

function Finish({ name, slug }: { name: string; slug: string }) {
  const ref = useRef<HTMLHeadingElement>(null)
  useEffect(() => ref.current?.focus(), [])
  return (
    <main className="mx-auto flex min-h-svh w-full max-w-lg flex-col items-center justify-center gap-6 px-6 py-12 text-center">
      <span className="grid size-16 place-items-center rounded-2xl bg-safran-soft">
        <HugeiconsIcon icon={Store01Icon} strokeWidth={1.8} className="size-8 text-primary-ink" />
      </span>
      <div className="flex flex-col gap-2">
        <h1 ref={ref} tabIndex={-1} className="font-display text-[28px] leading-tight font-semibold tracking-[-0.02em] outline-none">
          {name || "Votre boutique"} est prête
        </h1>
        <p className="text-[15px] text-muted-foreground">
          Elle sera visible à l’adresse <span className="font-medium text-foreground">{slug}.butiki.ci</span> dès que vous aurez choisi une offre. Vous avez {TRIAL_DAYS}{NB}jours pour finir de la préparer.
        </p>
      </div>
      <div className="flex w-full flex-col gap-2">
        <Button asChild size="xl" className="w-full">
          <a href="#/offres">Choisir une offre et publier</a>
        </Button>
        <Button asChild variant="ghost" size="lg" className="w-full">
          <a href="#/">Continuer la préparation</a>
        </Button>
      </div>
      <p className="text-xs text-muted-foreground">Dès {formatFCFA(5000)} par mois, sans commission sur vos ventes.</p>
    </main>
  )
}
