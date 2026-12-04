/*
 * Connexion et création de compte, comme sur Shopify : « Continuer avec Google » en premier,
 * puis l'e-mail ou le téléphone. Google gère l'authentification : Butiki ne voit jamais le mot de passe Google.
 * Rien n'est envoyé : la fenêtre de Google est remplacée par un cadre « Prototype ».
 */
import "@fontsource/roboto/latin-500.css"
import { useEffect, useRef, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowLeft01Icon, Mail01Icon, SecurityCheckIcon, SmartPhone01Icon } from "@hugeicons/core-free-icons"

import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Logo } from "../../src/components/logo"
import { COUNTRIES, examplePhone, formatPhone, getCountry, intlPhone, phoneDigits, phoneError } from "../../src/lib/countries"
import { setProto, useProto, type Session } from "../store"

const NB = " "

/* ------------------------------------------------------------------ */
/*  Bouton Google, conforme à la charte « Sign in with Google »        */
/*  (fond blanc, contour #747775, « G » en couleurs standard, Roboto    */
/*  Medium 14 px, marges 12 / 10 / 12 px). Texte traduit autorisé.      */
/* ------------------------------------------------------------------ */

function GoogleG({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 48 48" aria-hidden className={className}>
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  )
}

export function GoogleButton({ onClick, label = "Continuer avec Google" }: { onClick: () => void; label?: string }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex h-12 w-full items-center justify-center gap-[10px] rounded-full border border-[#747775] bg-white pr-3 pl-3 text-[14px] leading-5 text-[#1f1f1f] transition-colors hover:bg-[#f8f9fa] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring active:bg-[#eef0f2] dark:border-[#8e918f] dark:bg-[#131314] dark:text-[#e3e3e3] dark:hover:bg-[#1f1f20]"
      style={{ fontFamily: "Roboto, var(--font-sans)", fontWeight: 500 }}
    >
      <span className="grid size-5 place-items-center rounded-full dark:bg-white dark:p-[2px]">
        <GoogleG className="size-[18px] dark:size-4" />
      </span>
      {label}
    </button>
  )
}

/** Remplace la fenêtre officielle de Google, que le prototype n'imite pas. */
function GooglePrototype({ open, onClose, onPick }: { open: boolean; onClose: () => void; onPick: (s: Session) => void }) {
  const accounts: Session[] = [
    { provider: "google", name: "Awa Koné", email: "awa.kone.exemple@gmail.com", phoneVerified: false },
    { provider: "google", name: "Moussa Diop", email: "moussa.diop.exemple@gmail.com", phoneVerified: false },
  ]
  return (
    <Dialog open={open} onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogTitle>Connexion avec Google</DialogTitle>
        <DialogDescription>
          Dans le produit, la fenêtre officielle de Google s’ouvre ici. Google vérifie votre identité, puis transmet à Butiki votre nom et votre adresse e-mail. Butiki ne voit jamais votre mot de passe Google.
        </DialogDescription>
        <div className="flex flex-col gap-2 rounded-xl border-2 border-dashed border-border p-4">
          <p className="text-xs font-semibold text-muted-foreground">Prototype{NB}: choisissez un compte d’exemple</p>
          {accounts.map((a) => (
            <button
              key={a.email}
              type="button"
              onClick={() => onPick(a)}
              className="flex min-h-14 items-center gap-3 rounded-lg px-3 text-left hover:bg-accent focus-visible:outline-2 focus-visible:outline-ring"
            >
              <span aria-hidden className="grid size-9 shrink-0 place-items-center rounded-full bg-muted text-sm font-semibold">
                {a.name.split(" ").map((x) => x[0]).join("")}
              </span>
              <span className="flex min-w-0 flex-col">
                <span className="text-sm font-medium">{a.name}</span>
                <span className="truncate text-xs text-muted-foreground">{a.email}</span>
              </span>
            </button>
          ))}
          <button type="button" onClick={onClose} className="mt-1 min-h-11 rounded-lg text-sm text-muted-foreground hover:bg-accent focus-visible:outline-2 focus-visible:outline-ring">
            Simuler une annulation
          </button>
        </div>
      </DialogContent>
    </Dialog>
  )
}

/* ------------------------------------------------------------------ */
/*  Protections contre les abus (mêmes règles côté serveur)            */
/* ------------------------------------------------------------------ */

/** Adresses e-mail temporaires : refusées, elles servent surtout à ouvrir des boutiques jetables. */
const DISPOSABLE = ["yopmail.com", "mailinator.com", "tempmail.com", "temp-mail.org", "10minutemail.com", "guerrillamail.com", "trashmail.com", "jetable.org"]
export function emailError(v: string): string | null {
  const e = v.trim().toLowerCase()
  if (!e) return "Saisissez votre adresse e-mail."
  if (!/^[^\s@]+@[^\s@]+\.[a-z]{2,}$/.test(e)) return "Cette adresse e-mail n’est pas valide. Exemple : nom@gmail.com"
  if (DISPOSABLE.includes(e.split("@")[1] ?? "")) return "Les adresses e-mail temporaires ne sont pas acceptées. Utilisez votre adresse habituelle."
  return null
}
/** Prototype : un numéro qui finit par 0000 simule un numéro déjà lié à une boutique. */
export const phoneTaken = (digits: string) => digits.length >= 8 && digits.endsWith("0000")
export const MAX_CODE_TRIES = 5

/** Saisie d'un code à 6 chiffres, avec essais limités et renvoi après 30 s. */
export function CodeStep({ to, channel, onDone, onBack, alt }: { to: string; channel: "sms" | "email" | "app"; onDone: () => void; onBack?: () => void; alt?: ReactNode }) {
  const [code, setCode] = useState("")
  const [tries, setTries] = useState(0)
  const [err, setErr] = useState<string | null>(null)
  const [resendIn, setResendIn] = useState(30)
  const locked = tries >= MAX_CODE_TRIES
  useEffect(() => {
    if (channel === "app" || resendIn <= 0) return
    const t = window.setTimeout(() => setResendIn((s) => s - 1), 1000)
    return () => window.clearTimeout(t)
  }, [resendIn, channel])
  return (
    <form
      noValidate
      className="flex flex-col gap-4"
      onSubmit={(e) => {
        e.preventDefault()
        if (locked) return
        if (code.length !== 6) return setErr("Saisissez les 6 chiffres.")
        if (code === "000000") {
          const left = MAX_CODE_TRIES - tries - 1
          setTries((t) => t + 1)
          setCode("")
          return setErr(left > 0 ? `Code incorrect. Il vous reste ${left} essai${left > 1 ? "s" : ""}.` : null)
        }
        onDone()
      }}
    >
      <p className="text-[15px] text-muted-foreground">
        {channel === "app" ? "Ouvrez votre application d’authentification et saisissez le code affiché pour Butiki." : <>Code envoyé {channel === "sms" ? "par SMS au" : "à"} <span className="font-medium text-foreground tabular">{to}</span>.</>}
      </p>
      {locked ? (
        <p role="alert" className="rounded-xl bg-danger-soft px-4 py-3 text-sm text-danger">
          Trop d’essais. Par sécurité, réessayez dans 15{NB}minutes ou demandez un nouveau code.
        </p>
      ) : (
        <Field data-invalid={!!err || undefined}>
          <FieldLabel htmlFor="auth-code">Code à 6 chiffres</FieldLabel>
          <Input
            id="auth-code"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            autoFocus
            className="h-14 text-center text-2xl tracking-[0.5em] tabular"
            value={code}
            onChange={(e) => {
              setCode(e.target.value.replace(/\D/g, "").slice(0, 6))
              setErr(null)
            }}
            aria-invalid={!!err || undefined}
            aria-describedby="auth-code-hint"
          />
          {err && <FieldError>{err}</FieldError>}
          <FieldDescription id="auth-code-hint">Prototype{NB}: 6 chiffres au choix{NB}; 000000 simule un code faux.</FieldDescription>
        </Field>
      )}
      <Button type="submit" size="xl" className="w-full" disabled={locked}>Valider</Button>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 text-sm">
        {onBack && (
          <Button type="button" variant="link" className="h-auto px-0" onClick={onBack}>
            <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
            Modifier
          </Button>
        )}
        {channel !== "app" &&
          (resendIn > 0 ? (
            <span className="text-muted-foreground tabular" aria-live="polite">Nouveau code dans {resendIn}{NB}s</span>
          ) : (
            <Button type="button" variant="link" className="h-auto px-0" onClick={() => { setResendIn(30); setTries(0); setErr(null) }}>Renvoyer le code</Button>
          ))}
        {alt}
      </div>
    </form>
  )
}

/* ------------------------------------------------------------------ */
/*  Choix du moyen de connexion                                        */
/* ------------------------------------------------------------------ */

type Method = "choix" | "email" | "telephone" | "code"

/** Bloc partagé par la création de compte et la connexion. */
export function AuthChoice({ mode, onSession }: { mode: "inscription" | "connexion"; onSession: (s: Session) => void }) {
  const proto = useProto()
  const [method, setMethod] = useState<Method>("choix")
  const [via, setVia] = useState<"email" | "telephone">("email")
  const [google, setGoogle] = useState(false)
  const [email, setEmail] = useState("")
  const [phone, setPhone] = useState("")
  const [tried, setTried] = useState(false)
  const eErr = emailError(email)
  const pErr = phoneError(phone) ?? (mode === "inscription" && phoneTaken(phone) ? "Ce numéro est déjà lié à un compte Butiki. Connectez-vous plutôt." : null)

  if (method === "code") {
    return (
      <CodeStep
        to={via === "email" ? email.trim() : intlPhone(phone)}
        channel={via === "email" ? "email" : "sms"}
        onBack={() => setMethod(via)}
        onDone={() =>
          onSession(
            via === "email"
              ? { provider: "email", name: "", email: email.trim().toLowerCase(), phoneVerified: false }
              : { provider: "telephone", name: "", email: null, phone, phoneVerified: true },
          )
        }
        alt={via === "telephone" && <Button type="button" variant="link" className="h-auto px-0" onClick={() => toast("Code envoyé par WhatsApp", { description: "Prototype : rien n’est envoyé." })}>Recevoir par WhatsApp</Button>}
      />
    )
  }

  if (method === "email" || method === "telephone") {
    const isMail = method === "email"
    const error = tried ? (isMail ? eErr : pErr) : null
    return (
      <form
        noValidate
        className="flex flex-col gap-4"
        onSubmit={(e) => {
          e.preventDefault()
          setTried(true)
          if (isMail ? eErr : pErr) return
          setVia(method)
          setTried(false)
          setMethod("code")
        }}
      >
        {isMail ? (
          <Field data-invalid={!!error || undefined}>
            <FieldLabel htmlFor="auth-email">Adresse e-mail</FieldLabel>
            <Input id="auth-email" type="email" inputMode="email" autoComplete="email" autoFocus className="h-12 text-base" placeholder="nom@gmail.com" value={email} onChange={(e) => setEmail(e.target.value)} aria-invalid={!!error || undefined} />
            {error ? <FieldError>{error}</FieldError> : <FieldDescription>Nous vous envoyons un code{NB}: pas de mot de passe à retenir.</FieldDescription>}
          </Field>
        ) : (
          <>
            <Field>
              <FieldLabel htmlFor="auth-country">Pays</FieldLabel>
              <Select value={proto.country} onValueChange={(v: string) => { setProto({ country: v }); setPhone("") }}>
                <SelectTrigger id="auth-country" className="h-12 w-full text-base"><SelectValue /></SelectTrigger>
                <SelectContent>
                  {COUNTRIES.map((c) => (
                    <SelectItem key={c.code} value={c.code}>{c.name} <span className="text-muted-foreground tabular">+{c.dial}</span></SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Field>
            <Field data-invalid={!!error || undefined}>
              <FieldLabel htmlFor="auth-phone">Numéro de téléphone</FieldLabel>
              <div className="flex gap-2">
                <span className="inline-flex h-12 items-center rounded-lg bg-secondary px-3 text-base tabular">+{getCountry().dial}</span>
                <Input id="auth-phone" type="tel" inputMode="tel" autoComplete="tel-national" autoFocus className="h-12 text-base tabular" placeholder={formatPhone(examplePhone())} value={formatPhone(phone)} onChange={(e) => setPhone(phoneDigits(e.target.value))} aria-invalid={!!error || undefined} />
              </div>
              {error ? <FieldError>{error}</FieldError> : <FieldDescription>Vous recevrez un code par SMS.{mode === "inscription" && <> Prototype{NB}: un numéro finissant par 0000 simule un numéro déjà utilisé.</>}</FieldDescription>}
            </Field>
          </>
        )}
        <Button type="submit" size="xl" className="w-full">Recevoir le code</Button>
        <Button type="button" variant="ghost" className="w-full" onClick={() => { setTried(false); setMethod("choix") }}>
          <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
          Autres moyens de {mode === "inscription" ? "créer un compte" : "connexion"}
        </Button>
      </form>
    )
  }

  return (
    <div className="flex flex-col gap-3">
      <GoogleButton onClick={() => setGoogle(true)} />
      <div className="my-1 flex items-center gap-3 text-sm text-muted-foreground" role="separator" aria-label="ou">
        <span className="h-px flex-1 bg-border" />
        ou
        <span className="h-px flex-1 bg-border" />
      </div>
      <Button type="button" variant="outline" size="xl" className="h-auto min-h-12 w-full bg-card py-2 whitespace-normal" onClick={() => setMethod("email")}>
        <HugeiconsIcon icon={Mail01Icon} strokeWidth={1.8} />
        Continuer avec un e-mail
      </Button>
      <Button type="button" variant="outline" size="xl" className="h-auto min-h-12 w-full bg-card py-2 whitespace-normal" onClick={() => setMethod("telephone")}>
        <HugeiconsIcon icon={SmartPhone01Icon} strokeWidth={1.8} />
        Continuer avec un numéro de téléphone
      </Button>
      <GooglePrototype
        open={google}
        onClose={() => setGoogle(false)}
        onPick={(s) => {
          setGoogle(false)
          onSession(s)
        }}
      />
    </div>
  )
}

/** Mise en page centrée des pages de compte. */
export function AuthLayout({ title, desc, children, foot }: { title: string; desc?: ReactNode; children: ReactNode; foot?: ReactNode }) {
  const ref = useRef<HTMLHeadingElement>(null)
  useEffect(() => ref.current?.focus(), [title])
  return (
    <div className="relative flex min-h-svh flex-col items-center overflow-hidden bg-background px-4 py-10 md:justify-center">
      <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-[520px] bg-[radial-gradient(55%_60%_at_50%_0%,color-mix(in_oklab,var(--primary)_16%,transparent),transparent_70%)]" />
      <header className="relative mb-8">
        <a href="#/site" className="inline-flex rounded-md focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-ring" aria-label="Butiki, retour au site">
          <Logo className="h-7" />
        </a>
      </header>
      <main className="relative w-full max-w-[420px] rounded-[1.75rem] bg-card p-6 shadow-pop md:p-9">
        <div className="mb-6 flex flex-col gap-1.5">
          <h1 ref={ref} tabIndex={-1} className="font-display text-[26px] leading-tight font-semibold tracking-[-0.02em] outline-none">{title}</h1>
          {desc && <p className="text-[15px] text-muted-foreground">{desc}</p>}
        </div>
        {children}
      </main>
      {foot && (
        <footer className="relative mt-6 max-w-[420px] text-center text-sm text-muted-foreground">
          <p>{foot}</p>
        </footer>
      )}
    </div>
  )
}

export function Consent() {
  return (
    <p className="mt-5 text-xs leading-relaxed text-muted-foreground">
      En continuant, vous acceptez les <a href="#/site/cgu" className="underline underline-offset-2">conditions d’utilisation</a> et la <a href="#/site/confidentialite" className="underline underline-offset-2">politique de confidentialité</a> de Butiki.
    </p>
  )
}

/* ------------------------------------------------------------------ */
/*  Page « Se connecter »                                              */
/* ------------------------------------------------------------------ */

export function LoginPage() {
  const proto = useProto()
  const [pending, setPending] = useState<Session | null>(null)
  const finish = (s: Session) => {
    setProto({ session: { ...s, phoneVerified: true, phone: s.phone ?? proto.session?.phone } })
    window.location.hash = "/"
  }
  // Validation en deux étapes : demandée après Google, l'e-mail ou le téléphone si elle est activée.
  if (pending) {
    const sms = proto.twoStep === "sms"
    return (
      <AuthLayout title="Validation en deux étapes" desc="Une étape de plus pour protéger votre boutique et l’argent de vos clients.">
        <CodeStep
          to={sms ? intlPhone(proto.session?.phone ?? "0700000000") : ""}
          channel={sms ? "sms" : "app"}
          onDone={() => finish(pending)}
          onBack={() => setPending(null)}
          alt={<a href="#/connexion" className="text-sm font-medium underline underline-offset-2" onClick={(e) => { e.preventDefault(); toastBackup() }}>Utiliser un code de secours</a>}
        />
        <p className="mt-5 flex items-start gap-2 text-xs text-muted-foreground">
          <HugeiconsIcon icon={SecurityCheckIcon} strokeWidth={1.8} className="mt-px size-4 shrink-0" />
          Butiki ne vous demandera jamais ce code par téléphone, SMS ou WhatsApp. Ne le donnez à personne.
        </p>
      </AuthLayout>
    )
  }
  return (
    <AuthLayout
      title="Se connecter"
      desc="Retrouvez votre boutique."
      foot={<>Pas encore de boutique{" "}? <a href="#/bienvenue" className="font-medium text-primary-ink underline-offset-2 hover:underline">Créer ma boutique</a></>}
    >
      <AuthChoice mode="connexion" onSession={(s) => (proto.twoStep ? setPending(s) : finish(s))} />
      <Consent />
    </AuthLayout>
  )
}

function toastBackup() {
  toast("Codes de secours", { description: "Dans le produit, un champ permet de saisir l’un des 10 codes de secours que vous avez gardés." })
}

export const providerLabel = (s: Session) => (s.provider === "google" ? "Google" : s.provider === "email" ? "e-mail" : "téléphone")
