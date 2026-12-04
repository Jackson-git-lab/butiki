import { useEffect, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Location01Icon, PackageIcon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Field, FieldDescription, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { formatFCFA } from "../../src/lib/utils"
import { setProto, useProto } from "../store"
import { NB, StoreFrame, StoreTitle } from "./frame"
import { optionText, productOf } from "./lib"
import { formatPhone, getCountry, intlPhone, phoneDigits, phoneError } from "../../src/lib/countries"

const digits = (v: string, n: number) => v.replace(/\D+/g, "").slice(0, n)

/**
 * Compte client, facultatif (A.5.2 : commande en invité ou avec compte).
 * Connexion par numéro de téléphone et code SMS, comme pour les commerçants.
 */
export function AccountPage({ back }: { back: string | null }) {
  const proto = useProto()
  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-xl flex-col gap-6 px-4 pt-5 pb-16 md:pt-10">
        {proto.account ? <AccountHome /> : <SignIn back={back} />}
      </div>
    </StoreFrame>
  )
}

function SignIn({ back }: { back: string | null }) {
  const [step, setStep] = useState<1 | 2 | 3>(1)
  const [phone, setPhone] = useState("")
  const [code, setCode] = useState("")
  const [name, setName] = useState("")
  const [tried, setTried] = useState(false)
  const [resendIn, setResendIn] = useState(30)

  useEffect(() => {
    if (step !== 2 || resendIn <= 0) return
    const t = window.setTimeout(() => setResendIn((s) => s - 1), 1000)
    return () => window.clearTimeout(t)
  }, [step, resendIn])

  const error =
    step === 1 && phoneError(phone)
      ? phoneError(phone)
      : step === 2 && code.length !== 6
        ? "Saisissez les 6 chiffres reçus par SMS."
        : step === 3 && name.trim().length < 2
          ? "Indiquez votre nom."
          : null

  const submit = () => {
    setTried(true)
    if (error) {
      document.getElementById(`acc-${step}`)?.focus()
      return
    }
    setTried(false)
    if (step < 3) {
      setStep((s) => (s + 1) as 2 | 3)
      setResendIn(30)
      return
    }
    setProto({ account: { name: name.trim(), phone: formatPhone(phone) } })
    if (back === "commande") window.location.hash = "/boutique/commande"
  }

  const titles = {
    1: ["Se connecter", `Retrouvez vos commandes et vos adresses. Pas de mot de passe${NB}: un code par SMS suffit.`],
    2: ["Code de vérification", `Saisissez le code envoyé par SMS au ${intlPhone(phone)}.`],
    3: ["Votre nom", "Pour que le livreur sache qui demander."],
  } as const

  return (
    <>
      <StoreTitle back={{ href: back === "commande" ? "#/boutique/commande" : "#/boutique", label: "Retour" }}>{titles[step][0]}</StoreTitle>
      <form
        noValidate
        onSubmit={(e) => {
          e.preventDefault()
          submit()
        }}
        className="flex flex-col gap-5 rounded-2xl bg-card p-5 shadow-card"
      >
        <p className="text-muted-foreground">{titles[step][1]}</p>
        {step === 1 && (
          <Field data-invalid={(tried && !!error) || undefined}>
            <FieldLabel htmlFor="acc-1">Téléphone</FieldLabel>
            <InputGroup className="h-11 rounded-lg bg-card md:h-9">
              <InputGroupAddon>
                <InputGroupText>+{getCountry().dial}</InputGroupText>
              </InputGroupAddon>
              <InputGroupInput id="acc-1" type="tel" inputMode="numeric" autoComplete="tel-national" className="tabular" value={formatPhone(phone)} onChange={(e) => setPhone(phoneDigits(e.target.value))} aria-invalid={(tried && !!error) || undefined} />
            </InputGroup>
            {tried && error ? <FieldError>{error}</FieldError> : <FieldDescription>Vous recevrez un code par SMS.</FieldDescription>}
          </Field>
        )}
        {step === 2 && (
          <Field data-invalid={(tried && !!error) || undefined}>
            <FieldLabel htmlFor="acc-2">Code à 6 chiffres</FieldLabel>
            <Input id="acc-2" inputMode="numeric" autoComplete="one-time-code" className="text-center text-lg tracking-[0.4em] tabular" value={code} onChange={(e) => setCode(digits(e.target.value, 6))} aria-invalid={(tried && !!error) || undefined} />
            {tried && error ? <FieldError>{error}</FieldError> : <FieldDescription>Prototype{NB}: n’importe quels 6 chiffres conviennent.</FieldDescription>}
            <p className="text-sm">
              {resendIn > 0 ? (
                <span className="text-muted-foreground tabular" aria-live="polite">Renvoyer le code dans {resendIn}{NB}s</span>
              ) : (
                <button type="button" className="font-medium text-primary-ink underline-offset-2 hover:underline" onClick={() => setResendIn(30)}>Renvoyer le code</button>
              )}
            </p>
          </Field>
        )}
        {step === 3 && (
          <Field data-invalid={(tried && !!error) || undefined}>
            <FieldLabel htmlFor="acc-3">Nom et prénom</FieldLabel>
            <Input id="acc-3" autoComplete="name" value={name} onChange={(e) => setName(e.target.value)} aria-invalid={(tried && !!error) || undefined} />
            {tried && error && <FieldError>{error}</FieldError>}
          </Field>
        )}
        <Button type="submit" size="lg" className="h-12 rounded-full text-base">
          {step === 1 ? "Recevoir le code" : step === 2 ? "Vérifier" : "Créer mon compte"}
        </Button>
      </form>
      <p className="text-center text-sm text-muted-foreground">
        Pas envie de créer un compte{" "}?{" "}
        <a href="#/boutique/commande" className="font-medium text-primary-ink underline-offset-2 hover:underline">Commander en invité</a>
      </p>
    </>
  )
}

function AccountHome() {
  const proto = useProto()
  const acc = proto.account!
  const order = proto.order
  const address = proto.delivery?.mode === "livraison" ? proto.delivery : null
  return (
    <>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="flex flex-col gap-1">
          <StoreTitle>Bonjour {acc.name.split(" ")[0]}</StoreTitle>
          <p className="text-muted-foreground tabular">{intlPhone(acc.phone)}</p>
        </div>
        <Button variant="ghost" className="h-11 rounded-full" onClick={() => setProto({ account: null })}>Se déconnecter</Button>
      </div>

      <section aria-labelledby="acc-orders" className="flex flex-col gap-3">
        <h2 id="acc-orders" className="text-lg font-semibold">Mes commandes</h2>
        {order ? (
          <a href="#/boutique/suivi/exemple" className="flex items-center gap-3 rounded-2xl bg-card p-4 shadow-card hover:bg-accent/40 focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
            <img src={productOf(order.lines[0]!).images[0]?.src} alt="" width={56} height={56} className="size-14 rounded-xl bg-muted object-cover" />
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="font-medium tabular">Commande n°{NB}{order.id}</span>
              <span className="truncate text-sm text-muted-foreground">
                {order.lines.map((l) => `${l.qty} × ${productOf(l).name}${optionText(l) ? ` (${optionText(l)})` : ""}`).join(", ")}
              </span>
            </span>
            <span className="font-medium tabular">{formatFCFA(order.total)}</span>
          </a>
        ) : (
          <div className="flex flex-col items-center gap-2 rounded-2xl bg-card px-6 py-10 text-center shadow-card">
            <HugeiconsIcon icon={PackageIcon} strokeWidth={1.6} className="size-9 text-muted-foreground" />
            <p className="font-medium">Pas encore de commande</p>
            <Button asChild variant="outline" className="mt-1 h-11 rounded-full px-5">
              <a href="#/boutique/collection">Voir les produits</a>
            </Button>
          </div>
        )}
      </section>

      <section aria-labelledby="acc-addr" className="flex flex-col gap-3">
        <h2 id="acc-addr" className="text-lg font-semibold">Mes adresses</h2>
        {address ? (
          <div className="flex items-start gap-3 rounded-2xl bg-card p-4 shadow-card">
            <HugeiconsIcon icon={Location01Icon} strokeWidth={2} className="mt-0.5 size-5 shrink-0 text-muted-foreground" />
            <div className="flex min-w-0 flex-1 flex-col text-sm">
              <span className="font-medium">{address.area}, {address.city}</span>
              {address.landmark && <span className="text-muted-foreground">{address.landmark}</span>}
            </div>
            <Button variant="ghost" size="sm" className="h-9 rounded-full" onClick={() => setProto({ delivery: null })}>Supprimer</Button>
          </div>
        ) : (
          <p className="rounded-2xl bg-card p-4 text-sm text-muted-foreground shadow-card">
            Votre adresse sera enregistrée à votre prochaine commande, pour ne pas la ressaisir.
          </p>
        )}
      </section>
    </>
  )
}
