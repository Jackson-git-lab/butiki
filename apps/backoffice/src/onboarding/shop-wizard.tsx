import { ArrowLeft01Icon, Store01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Logo } from "@butiki/ui/components/logo"
import { Button } from "@butiki/ui/components/ui/button"
import { Progress } from "@butiki/ui/components/ui/progress"
import { toast } from "@butiki/ui/components/ui/sonner"
import {
  examplePhone,
  formatPhone,
  getCountry,
  intlPhone,
  OPEN_COUNTRIES,
  phoneDigits,
  setCountryCode,
} from "@butiki/ui/lib/countries"
import { formatFCFA } from "@butiki/ui/lib/utils"
import { useCallback, useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useNavigate } from "react-router"
import { AuthError, type AuthFailure } from "../auth/auth-api"
import { failureMessage, lockedMessage } from "../auth/messages"
import { ReauthDialog } from "../auth/reauth-dialog"
import { HOME } from "../auth/use-signed-in-redirect"
import { usePhoneSignIn } from "../auth/use-phone-sign-in"
import { TRIAL_DAYS } from "../pages/sign-up"
import { clearDraft, emptyDraft, loadDraft, saveDraft, savePendingSetup, slugify, type Draft } from "./draft"
import { createShop, currentAccount, sendPhoneCode, slugAvailability, verifyPhone } from "./shop-api"
import {
  CategoryStep,
  CodeField,
  LookStep,
  NameStep,
  PaymentStep,
  PhoneStep,
  ProductStep,
  TemplateStep,
  type SlugState,
} from "./wizard-steps"

const TOTAL = 8
/** Étapes du numéro de téléphone, sautées quand le compte en a déjà un ou qu'aucun SMS ne peut partir. */
const PHONE_STEPS = 2

type Account = NonNullable<Awaited<ReturnType<typeof currentAccount>>>

/**
 * « Créez votre boutique », après la création du compte : 8 questions, une par écran, puis la boutique est créée
 * en brouillon. Les réponses sont gardées sur l'appareil à chaque changement : on reprend là où on s'était arrêté.
 */
export function ShopWizardPage() {
  const navigate = useNavigate()
  const [account, setAccount] = useState<Account | null>(null)
  const phoneOpen = usePhoneSignIn()

  useEffect(() => {
    let active = true
    currentAccount()
      .then((me) => {
        if (!active) return
        if (!me) void navigate("/bienvenue", { replace: true })
        else if (me.shopId) void navigate(HOME, { replace: true })
        else setAccount(me)
      })
      .catch(() => active && setAccount(null))
    return () => {
      active = false
    }
  }, [navigate])

  if (!account?.accountId || phoneOpen === undefined) return null
  return <Wizard accountId={account.accountId} hasPhone={!!account.phone || !phoneOpen} />
}

function initialDraft(accountId: string, hasPhone: boolean): Draft {
  const draft = { ...emptyDraft(getCountry().code), ...loadDraft(accountId) }
  // Un brouillon peut désigner un pays où l'inscription n'est pas ouverte : le serveur le refuserait.
  if (!OPEN_COUNTRIES.some((c) => c.code === draft.countryCode)) {
    draft.countryCode = OPEN_COUNTRIES[0]!.code
    draft.phone = ""
  }
  if (hasPhone && draft.step <= PHONE_STEPS) draft.step = PHONE_STEPS + 1
  setCountryCode(draft.countryCode)
  return draft
}

function Wizard({ accountId, hasPhone }: { accountId: string; hasPhone: boolean }) {
  const { t } = useTranslation()
  const { t: w } = useTranslation(undefined, { keyPrefix: "backoffice.wizard" })
  const [draft, setDraft] = useState(() => initialDraft(accountId, hasPhone))
  const [tried, setTried] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [code, setCode] = useState("")
  const [locked, setLocked] = useState<string | null>(null)
  const [resendIn, setResendIn] = useState(0)
  // Appel à reprendre une fois l'identité confirmée.
  const [retry, setRetry] = useState<"send" | "verify" | null>(null)
  const [logo, setLogo] = useState<File | null>(null)
  const [photo, setPhoto] = useState<File | null>(null)
  const [slugCheck, setSlugCheck] = useState<{ slug: string; state: SlugState } | null>(null)
  const [created, setCreated] = useState<{ name: string; slug: string } | null>(null)
  const headingRef = useRef<HTMLHeadingElement>(null)

  const step = draft.step
  const country = getCountry()
  const slug = draft.slugEdited ? slugify(draft.slug) : slugify(draft.name)
  const slugState: SlugState =
    step !== 3 || slug.length < 3 ? "idle" : slugCheck?.slug === slug ? slugCheck.state : "checking"
  const phone = `+${country.dial}${phoneDigits(draft.phone, country)}`

  const change = useCallback((patch: Partial<Draft>) => {
    if (patch.countryCode) setCountryCode(patch.countryCode)
    setServerError(null)
    setDraft((d) => ({ ...d, ...patch }))
  }, [])

  useEffect(() => saveDraft(accountId, draft), [accountId, draft])

  // Le titre de chaque étape reçoit le focus : le lecteur d'écran annonce la nouvelle question.
  useEffect(() => {
    headingRef.current?.focus()
    window.scrollTo?.({ top: 0 })
  }, [step])

  useEffect(() => {
    if (resendIn <= 0) return
    const timer = window.setTimeout(() => setResendIn((s) => s - 1), 1000)
    return () => window.clearTimeout(timer)
  }, [resendIn])

  // Disponibilité de l'adresse, 300 ms après la dernière frappe ; la création la revérifie de toute façon.
  useEffect(() => {
    if (step !== 3 || slug.length < 3) return
    const controller = new AbortController()
    const timer = window.setTimeout(() => {
      slugAvailability(slug, controller.signal)
        .then((r) => setSlugCheck({ slug, state: r.available ? "available" : (r.reason ?? "TAKEN") }))
        .catch(() => !controller.signal.aborted && setSlugCheck({ slug, state: "unknown" }))
    }, 300)
    return () => {
      window.clearTimeout(timer)
      controller.abort()
    }
  }, [step, slug])

  function localError(): string | null {
    switch (step) {
      case 1:
        return phoneDigits(draft.phone, country).length === country.digits
          ? null
          : t("backoffice.auth.errors.phoneInvalid", {
              digits: country.digits,
              example: formatPhone(examplePhone(country), country),
            })
      case 2:
        return code.length === 6 ? null : t("backoffice.auth.errors.codeLength")
      case 3:
        if (draft.name.trim().length < 2) return w("errors.nameRequired")
        if (slug.length < 3) return w("errors.slugShort")
        if (slugState === "INVALID") return w("errors.slugInvalid")
        if (slugState === "RESERVED") return w("errors.slugReserved")
        if (slugState === "TAKEN") return w("errors.slugTaken")
        return null
      case 4:
        return draft.category ? null : w("errors.categoryRequired")
      case 7:
        if (draft.productName.trim().length < 2) return w("errors.productName")
        return draft.productPrice == null || draft.productPrice <= 0 ? w("errors.productPrice") : null
      default:
        return null
    }
  }

  const error = (tried ? localError() : null) ?? serverError

  function goTo(next: number) {
    setTried(false)
    setServerError(null)
    setDraft((d) => ({ ...d, step: next }))
  }

  function showFailure(e: unknown) {
    if (!(e instanceof AuthError)) throw e
    const failure: AuthFailure = e.failure
    if (failure.kind === "problem" && failure.code === "otp.locked") {
      setLocked(lockedMessage(failure.retryAfterSeconds ?? 15 * 60, t))
    } else if (failure.kind === "problem" && failure.code === "otp.resend-too-soon") {
      setResendIn(failure.retryAfterSeconds ?? 60)
    } else {
      setServerError(failureMessage(failure, t))
    }
    return failure
  }

  /** Vrai si l'API veut une authentification récente : le dialogue s'ouvre et l'appel reprendra ensuite. */
  function askReauthentication(e: unknown, action: "send" | "verify") {
    if (!(e instanceof AuthError) || e.failure.kind !== "problem") return false
    if (e.failure.code !== "auth.reauthentication-required" && e.failure.code !== "mfa.required") return false
    setServerError(w("errors.reauthentication"))
    setRetry(action)
    return true
  }

  async function run(action: () => Promise<void>) {
    setBusy(true)
    try {
      await action()
    } catch (e) {
      if (!askReauthentication(e, "verify")) showFailure(e)
    } finally {
      setBusy(false)
    }
  }

  async function sendCode() {
    try {
      const sent = await sendPhoneCode(phone)
      setResendIn(sent.resendInSeconds ?? 60)
      return true
    } catch (e) {
      if (askReauthentication(e, "send")) return false
      const failure = showFailure(e)
      // Un code vient déjà de partir vers ce numéro : on passe à sa saisie.
      return failure.kind === "problem" && failure.code === "otp.resend-too-soon"
    }
  }

  async function finish() {
    try {
      const shop = await createShop({
        name: draft.name.trim(),
        slug,
        category: draft.category!,
        template: draft.template,
        country: draft.countryCode,
        primaryColor: draft.color,
      })
      savePendingSetup(shop.id!, {
        productName: draft.productName.trim(),
        productPrice: draft.productPrice!,
        cashOnDelivery: draft.cashOnDelivery,
      })
      clearDraft(accountId)
      setCreated({ name: shop.name ?? draft.name.trim(), slug: shop.slug ?? slug })
    } catch (e) {
      if (!(e instanceof AuthError) || e.failure.kind !== "problem") throw e
      const problem = e.failure.code
      if (problem.startsWith("slug.")) {
        // L'adresse a été prise entre-temps : retour à l'étape du nom.
        goTo(3)
        setSlugCheck({
          slug,
          state: problem === "slug.reserved" ? "RESERVED" : problem === "slug.invalid" ? "INVALID" : "TAKEN",
        })
        setTried(true)
      } else if (problem === "shop.limit-reached") {
        setServerError(w("errors.limitReached"))
      } else {
        throw e
      }
    }
  }

  async function next() {
    if (busy) return
    setTried(true)
    if (localError() || (step === 3 && slugState === "checking")) return
    if (step === 1) {
      await run(async () => {
        if (await sendCode()) {
          setCode("")
          setLocked(null)
          goTo(2)
        }
      })
    } else if (step === 2) {
      await run(async () => {
        await verifyPhone(phone, code)
        goTo(3)
      })
    } else if (step === TOTAL) {
      await run(finish)
    } else {
      goTo(step + 1)
    }
  }

  function resendCode() {
    void sendCode().then((ok) => ok && toast(t("backoffice.auth.code.resent")))
  }

  function resume() {
    const action = retry
    setRetry(null)
    setServerError(null)
    // À l'étape du code, un envoi refusé était un renvoi.
    if (action === "send" && step === 2) resendCode()
    else void next()
  }

  function back() {
    if (step === PHONE_STEPS + 1 && hasPhone) return
    goTo(Math.max(1, step - 1))
  }

  if (created) return <Finish name={created.name} slug={created.slug} />

  const titleKeys = ["phone", "code", "name", "category", "template", "look", "product", "payment"] as const
  const titleKey = titleKeys[step - 1]!
  const firstStep = hasPhone ? PHONE_STEPS + 1 : 1
  const canGoBack = step > firstStep

  return (
    <div className="flex min-h-svh flex-col bg-background">
      <header className="sticky top-0 z-10 border-b border-border/60 bg-background/80 pt-[env(safe-area-inset-top)] backdrop-blur-xl">
        <div className="mx-auto flex h-14 w-full max-w-lg items-center gap-3 px-4">
          {canGoBack ? (
            <Button variant="ghost" size="icon" onClick={back} aria-label={w("back")} className="-ml-2 size-10">
              <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-5" />
            </Button>
          ) : (
            <Logo className="h-6" />
          )}
          <span className="ml-auto text-sm text-muted-foreground tabular">{w("stepOf", { step, total: TOTAL })}</span>
        </div>
        <Progress
          value={(step / TOTAL) * 100}
          className="h-1 rounded-none"
          aria-label={w("stepOf", { step, total: TOTAL })}
        />
      </header>

      <main className="mx-auto flex w-full max-w-lg flex-1 flex-col gap-6 px-4 pt-8 pb-36">
        <div className="flex flex-col gap-2">
          <h1
            ref={headingRef}
            tabIndex={-1}
            className="font-display text-[26px] leading-tight font-semibold tracking-[-0.02em] outline-none"
          >
            {w(`${titleKey}.title`)}
          </h1>
          <p className="text-[15px] text-muted-foreground">
            {w(`${titleKey}.description`, { phone: intlPhone(draft.phone, country) })}
          </p>
        </div>

        <form
          id="step-form"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            void next()
          }}
          className="flex flex-col gap-5"
        >
          {step === 1 && <PhoneStep draft={draft} change={change} error={error} />}
          {step === 2 && (
            <CodeField
              code={code}
              setCode={(c) => {
                setCode(c)
                setServerError(null)
              }}
              error={error}
              locked={locked}
              resend={
                resendIn > 0 ? (
                  <span className="text-muted-foreground tabular" aria-live="polite">
                    {t("backoffice.auth.code.resendIn", { seconds: resendIn })}
                  </span>
                ) : (
                  <Button type="button" variant="link" className="h-auto px-0" onClick={resendCode}>
                    {t("backoffice.auth.code.resend")}
                  </Button>
                )
              }
            />
          )}
          {step === 3 && (
            <NameStep
              draft={draft}
              change={change}
              slug={slug}
              slugState={slugState}
              error={error}
              showCountry={hasPhone}
            />
          )}
          {step === 4 && <CategoryStep draft={draft} change={change} error={error} />}
          {step === 5 && <TemplateStep draft={draft} change={change} />}
          {step === 6 && <LookStep draft={draft} change={change} logo={logo} setLogo={setLogo} />}
          {step === 7 && <ProductStep draft={draft} change={change} photo={photo} setPhoto={setPhoto} error={error} />}
          {step === 8 && <PaymentStep draft={draft} change={change} error={error} />}
        </form>
        {retry && <ReauthDialog onVerified={resume} onCancel={() => setRetry(null)} />}
      </main>

      <div className="fixed inset-x-0 bottom-0 border-t border-border/60 bg-background/85 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl">
        <div className="mx-auto flex w-full max-w-lg flex-col gap-2 px-4 py-3">
          <Button
            type="submit"
            form="step-form"
            size="xl"
            className="w-full"
            disabled={busy || (step === 2 && !!locked)}
          >
            {busy && step === TOTAL
              ? w("creating")
              : step === 1
                ? w("phone.submit")
                : step === TOTAL
                  ? w("finish")
                  : w("continue")}
          </Button>
          {step === 6 && (
            <Button type="button" variant="ghost" className="w-full" onClick={() => goTo(step + 1)}>
              {w("skip")}
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}

function Finish({ name, slug }: { name: string; slug: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.wizard.done" })
  const ref = useRef<HTMLHeadingElement>(null)
  useEffect(() => ref.current?.focus(), [])
  return (
    <main className="mx-auto flex min-h-svh w-full max-w-lg flex-col items-center justify-center gap-6 px-6 py-12 text-center">
      <span className="grid size-16 place-items-center rounded-2xl bg-safran-soft">
        <HugeiconsIcon icon={Store01Icon} strokeWidth={1.8} className="size-8 text-primary-ink" />
      </span>
      <div className="flex flex-col gap-2">
        <h1
          ref={ref}
          tabIndex={-1}
          className="font-display text-[28px] leading-tight font-semibold tracking-[-0.02em] outline-none"
        >
          {t("title", { name })}
        </h1>
        <p className="text-[15px] text-muted-foreground">
          {t("description", { address: `${slug}.butiki.ci`, days: TRIAL_DAYS })}
        </p>
      </div>
      <Button asChild size="xl" className="w-full">
        <Link to={HOME} replace>
          {t("dashboard")}
        </Link>
      </Button>
      <p className="text-xs text-muted-foreground">{t("pricing", { price: formatFCFA(5000) })}</p>
    </main>
  )
}
