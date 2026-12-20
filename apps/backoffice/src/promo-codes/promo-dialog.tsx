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
import { InputGroup, InputGroupAddon, InputGroupText } from "@butiki/ui/components/ui/input-group"
import { toast } from "@butiki/ui/components/ui/sonner"
import { Switch } from "@butiki/ui/components/ui/switch"
import { getCountry } from "@butiki/ui/lib/countries"
import { useState, type FormEvent, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { AmountInput } from "../amount-input"
import {
  CODE_PATTERN,
  createPromoCode,
  deactivatePromoCode,
  deletePromoCode,
  fromIso,
  normalizeCode,
  problemCode,
  problemFields,
  toIso,
  updatePromoCode,
  type PromoCode,
  type PromoCodeRequest,
} from "./promo-api"

type Kind = "PERCENT" | "FIXED"
type FieldName =
  | "code"
  | "percentOff"
  | "amountOff"
  | "maxDiscountAmount"
  | "minOrderAmount"
  | "startsAt"
  | "endsAt"
  | "maxUses"
  | "maxUsesPerCustomer"

type Props = {
  shopId: string
  /** Code à modifier, « new » pour une création, null : fermé. */
  promo: PromoCode | "new" | null
  onClose: () => void
  /** Le code a changé (créé, modifié, désactivé, supprimé ou relu après un conflit) : recharger la liste. */
  onChanged: () => void
}

const digits = (input: string) => input.replace(/\D/g, "")
const count = (input: string) => (input ? Number(input) : undefined)

/** Création et modification d'un code promo. */
export function PromoDialog({ shopId, promo, onClose, onChanged }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.promo.dialog" })
  const { t: tPromo } = useTranslation(undefined, { keyPrefix: "backoffice.promo" })
  const current = promo && promo !== "new" ? promo : null
  const [seed, setSeed] = useState<Props["promo"]>(null)
  const [code, setCode] = useState("")
  const [kind, setKind] = useState<Kind>("PERCENT")
  const [percent, setPercent] = useState("")
  const [amount, setAmount] = useState<number | null>(null)
  const [cap, setCap] = useState<number | null>(null)
  const [min, setMin] = useState<number | null>(null)
  const [startsAt, setStartsAt] = useState("")
  const [endsAt, setEndsAt] = useState("")
  const [maxUses, setMaxUses] = useState("")
  const [perCustomer, setPerCustomer] = useState("")
  const [active, setActive] = useState(true)
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [server, setServer] = useState<Partial<Record<FieldName, string>>>({})
  const [notice, setNotice] = useState<"conflict" | "in-use" | "not-found" | "generic" | null>(null)
  const [confirmDelete, setConfirmDelete] = useState(false)

  // Préremplir à l'ouverture.
  if (promo !== seed) {
    setSeed(promo)
    setCode(current?.code ?? "")
    setKind(current?.kind ?? "PERCENT")
    setPercent(current?.percentOff != null ? String(current.percentOff) : "")
    setAmount(current?.amountOff ?? null)
    setCap(current?.maxDiscountAmount ?? null)
    setMin(current?.minOrderAmount ? current.minOrderAmount : null)
    setStartsAt(fromIso(current?.startsAt))
    setEndsAt(fromIso(current?.endsAt))
    setMaxUses(current?.maxUses != null ? String(current.maxUses) : "")
    setPerCustomer(current?.maxUsesPerCustomer != null ? String(current.maxUsesPerCustomer) : "")
    setActive(current?.active ?? true)
    setTried(false)
    setServer({})
    setNotice(null)
    setConfirmDelete(false)
  }

  // Un code déjà utilisé garde son nom et sa nature : les commandes passées s'y réfèrent.
  const locked = !!current && current.usedCount > 0

  const percentValue = percent ? Number(percent) : null
  const errors: Partial<Record<FieldName, string>> = {}
  if (!CODE_PATTERN.test(code)) errors.code = t("errors.code")
  if (kind === "PERCENT" && (percentValue == null || percentValue < 1 || percentValue > 100))
    errors.percentOff = t("errors.percent")
  if (kind === "FIXED" && (amount == null || amount < 1)) errors.amountOff = t("errors.amount")
  if (kind === "PERCENT" && cap != null && cap < 1) errors.maxDiscountAmount = t("errors.cap")
  const start = startsAt ? new Date(startsAt).getTime() : null
  const end = endsAt ? new Date(endsAt).getTime() : null
  // Sans début, le code commence à l’enregistrement : l’API refuse alors une fin déjà passée (promo.invalid).
  if (end != null && (Number.isNaN(end) || (start != null && end <= start))) errors.endsAt = t("errors.endsAt")
  if (maxUses && Number(maxUses) < 1) errors.maxUses = t("errors.uses")
  if (perCustomer && Number(perCustomer) < 1) errors.maxUsesPerCustomer = t("errors.uses")

  const message = (name: FieldName) => (tried ? errors[name] : undefined) ?? server[name]
  const invalid = (name: FieldName) => !!message(name) || undefined
  const clear = (name: FieldName) => server[name] && setServer({ ...server, [name]: undefined })

  function body(): PromoCodeRequest {
    return {
      code,
      kind,
      percentOff: kind === "PERCENT" ? percentValue! : undefined,
      amountOff: kind === "FIXED" ? amount! : undefined,
      maxDiscountAmount: kind === "PERCENT" && cap ? cap : undefined,
      minOrderAmount: min ?? 0,
      startsAt: toIso(startsAt),
      endsAt: toIso(endsAt),
      maxUses: count(maxUses),
      maxUsesPerCustomer: count(perCustomer),
      active: current ? undefined : active,
    }
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setTried(true)
    setNotice(null)
    if (Object.keys(errors).length) return
    setBusy(true)
    try {
      if (current) await updatePromoCode(shopId, current.id, current.version, body())
      else await createPromoCode(shopId, body())
      toast.success(current ? t("updated") : t("created"))
      onChanged()
      onClose()
    } catch (err) {
      const reason = problemCode(err)
      if (reason === "promo.invalid") {
        const fields = problemFields(err)
        const next: Partial<Record<FieldName, string>> = {}
        for (const field of fields) next[field as FieldName] = t("errors.server")
        setServer(next)
        setNotice(fields.length ? null : "generic")
      } else if (reason === "promo.code-taken") {
        setServer({ code: t("errors.taken") })
      } else if (reason === "promo.conflict") {
        setNotice("conflict")
      } else if (reason === "promo.in-use") {
        setNotice("in-use")
      } else if (reason === "promo.not-found") {
        setNotice("not-found")
        onChanged()
      } else {
        setNotice("generic")
      }
    } finally {
      setBusy(false)
    }
  }

  async function remove() {
    if (!current) return
    setBusy(true)
    try {
      await deletePromoCode(shopId, current.id)
      toast(t("deleted", { code: current.code }))
      onChanged()
      onClose()
    } catch (err) {
      setConfirmDelete(false)
      const reason = problemCode(err)
      setNotice(reason === "promo.in-use" ? "in-use" : reason === "promo.not-found" ? "not-found" : "generic")
    } finally {
      setBusy(false)
    }
  }

  async function deactivate() {
    if (!current) return
    setBusy(true)
    try {
      await deactivatePromoCode(shopId, current.id)
      toast.success(t("deactivated", { code: current.code }))
      onChanged()
      onClose()
    } catch {
      setNotice("generic")
    } finally {
      setBusy(false)
    }
  }

  const currencyLabel = getCountry().currencyLabel
  const money = (id: string, value: number | null, set: (v: number | null) => void, name: FieldName) => (
    <InputGroup className="h-11 rounded-lg bg-card md:h-9">
      <AmountInput
        id={id}
        className="tabular"
        value={value}
        onChange={(v) => {
          set(v)
          clear(name)
        }}
        aria-invalid={invalid(name)}
        aria-describedby={invalid(name) ? `${id}-error` : undefined}
      />
      <InputGroupAddon align="inline-end">
        <InputGroupText>{currencyLabel}</InputGroupText>
      </InputGroupAddon>
    </InputGroup>
  )
  const error = (id: string, name: FieldName): ReactNode =>
    message(name) && <FieldError id={`${id}-error`}>{message(name)}</FieldError>

  return (
    <Dialog open={!!promo} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90svh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{current ? t("editTitle", { code: current.code }) : t("addTitle")}</DialogTitle>
          <DialogDescription>{t("description")}</DialogDescription>
        </DialogHeader>

        {notice && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-lg bg-danger-soft p-3 text-sm text-danger"
          >
            <p>{t(`notice.${notice}`)}</p>
            {notice === "conflict" && (
              <Button
                variant="outline"
                className="min-h-11"
                onClick={() => {
                  onChanged()
                  onClose()
                }}
              >
                {t("reload")}
              </Button>
            )}
            {notice === "in-use" && current?.active && (
              <Button variant="outline" className="min-h-11" disabled={busy} onClick={deactivate}>
                {t("deactivate")}
              </Button>
            )}
          </div>
        )}

        <form id="promo-form" noValidate onSubmit={submit}>
          <FieldGroup className="gap-4">
            <Field data-invalid={invalid("code")}>
              <FieldLabel htmlFor="promo-code">{t("code")}</FieldLabel>
              <Input
                id="promo-code"
                value={code}
                disabled={locked}
                autoCapitalize="characters"
                autoComplete="off"
                spellCheck={false}
                maxLength={32}
                className="min-h-11 font-mono uppercase md:min-h-9"
                aria-invalid={invalid("code")}
                aria-describedby={invalid("code") ? "promo-code-error" : "promo-code-hint"}
                onChange={(e) => {
                  setCode(normalizeCode(e.target.value))
                  clear("code")
                }}
              />
              {error("promo-code", "code") || (
                <FieldDescription id="promo-code-hint">{locked ? t("lockedHint") : t("codeHint")}</FieldDescription>
              )}
            </Field>

            <fieldset className="flex flex-col gap-2" disabled={locked}>
              <legend className="mb-2 text-sm font-medium">{t("kind")}</legend>
              <div className="grid grid-cols-2 gap-2">
                {(["PERCENT", "FIXED"] as const).map((value) => (
                  <label
                    key={value}
                    className="flex min-h-11 cursor-pointer items-center gap-2 rounded-lg border border-input px-3 text-sm has-[:checked]:border-foreground has-[:checked]:bg-secondary has-[:disabled]:opacity-60"
                  >
                    <input
                      type="radio"
                      name="promo-kind"
                      value={value}
                      checked={kind === value}
                      onChange={() => setKind(value)}
                    />
                    {tPromo(`kinds.${value}`)}
                  </label>
                ))}
              </div>
            </fieldset>

            {kind === "PERCENT" ? (
              <div className="grid gap-4 sm:grid-cols-2">
                <Field data-invalid={invalid("percentOff")}>
                  <FieldLabel htmlFor="promo-percent">{t("percent")}</FieldLabel>
                  <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                    <Input
                      id="promo-percent"
                      inputMode="numeric"
                      autoComplete="off"
                      className="tabular border-0 shadow-none"
                      value={percent}
                      aria-invalid={invalid("percentOff")}
                      aria-describedby={invalid("percentOff") ? "promo-percent-error" : undefined}
                      onChange={(e) => {
                        setPercent(digits(e.target.value).slice(0, 3))
                        clear("percentOff")
                      }}
                    />
                    <InputGroupAddon align="inline-end">
                      <InputGroupText>%</InputGroupText>
                    </InputGroupAddon>
                  </InputGroup>
                  {error("promo-percent", "percentOff")}
                </Field>
                <Field data-invalid={invalid("maxDiscountAmount")}>
                  <FieldLabel htmlFor="promo-cap">{t("cap")}</FieldLabel>
                  {money("promo-cap", cap, setCap, "maxDiscountAmount")}
                  {error("promo-cap", "maxDiscountAmount") || <FieldDescription>{t("capHint")}</FieldDescription>}
                </Field>
              </div>
            ) : (
              <Field data-invalid={invalid("amountOff")}>
                <FieldLabel htmlFor="promo-amount">{t("amount")}</FieldLabel>
                {money("promo-amount", amount, setAmount, "amountOff")}
                {error("promo-amount", "amountOff")}
              </Field>
            )}

            <Field data-invalid={invalid("minOrderAmount")}>
              <FieldLabel htmlFor="promo-min">{t("min")}</FieldLabel>
              {money("promo-min", min, setMin, "minOrderAmount")}
              {error("promo-min", "minOrderAmount") || <FieldDescription>{t("minHint")}</FieldDescription>}
            </Field>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field data-invalid={invalid("startsAt")}>
                <FieldLabel htmlFor="promo-start">{t("startsAt")}</FieldLabel>
                <Input
                  id="promo-start"
                  type="datetime-local"
                  className="min-h-11 md:min-h-9"
                  value={startsAt}
                  aria-invalid={invalid("startsAt")}
                  onChange={(e) => {
                    setStartsAt(e.target.value)
                    clear("endsAt")
                  }}
                />
                <FieldDescription>{t("startsAtHint")}</FieldDescription>
              </Field>
              <Field data-invalid={invalid("endsAt")}>
                <FieldLabel htmlFor="promo-end">{t("endsAt")}</FieldLabel>
                <Input
                  id="promo-end"
                  type="datetime-local"
                  className="min-h-11 md:min-h-9"
                  value={endsAt}
                  aria-invalid={invalid("endsAt")}
                  aria-describedby={invalid("endsAt") ? "promo-end-error" : undefined}
                  onChange={(e) => {
                    setEndsAt(e.target.value)
                    clear("endsAt")
                  }}
                />
                {error("promo-end", "endsAt") || <FieldDescription>{t("endsAtHint")}</FieldDescription>}
              </Field>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field data-invalid={invalid("maxUses")}>
                <FieldLabel htmlFor="promo-uses">{t("maxUses")}</FieldLabel>
                <Input
                  id="promo-uses"
                  inputMode="numeric"
                  autoComplete="off"
                  className="min-h-11 md:min-h-9"
                  value={maxUses}
                  aria-invalid={invalid("maxUses")}
                  aria-describedby={invalid("maxUses") ? "promo-uses-error" : undefined}
                  onChange={(e) => {
                    setMaxUses(digits(e.target.value).slice(0, 9))
                    clear("maxUses")
                  }}
                />
                {error("promo-uses", "maxUses") || <FieldDescription>{t("unlimitedHint")}</FieldDescription>}
              </Field>
              <Field data-invalid={invalid("maxUsesPerCustomer")}>
                <FieldLabel htmlFor="promo-customer">{t("perCustomer")}</FieldLabel>
                <Input
                  id="promo-customer"
                  inputMode="numeric"
                  autoComplete="off"
                  className="min-h-11 md:min-h-9"
                  value={perCustomer}
                  aria-invalid={invalid("maxUsesPerCustomer")}
                  aria-describedby={invalid("maxUsesPerCustomer") ? "promo-customer-error" : undefined}
                  onChange={(e) => {
                    setPerCustomer(digits(e.target.value).slice(0, 9))
                    clear("maxUsesPerCustomer")
                  }}
                />
                {error("promo-customer", "maxUsesPerCustomer") || (
                  <FieldDescription>{t("unlimitedHint")}</FieldDescription>
                )}
              </Field>
            </div>

            {!current && (
              <div className="flex items-start justify-between gap-4">
                <label htmlFor="promo-active" className="flex min-h-11 flex-col justify-center gap-0.5">
                  <span className="text-sm font-medium">{t("active")}</span>
                  <span className="text-sm text-muted-foreground">{t("activeHint")}</span>
                </label>
                <Switch id="promo-active" checked={active} onCheckedChange={setActive} />
              </div>
            )}
          </FieldGroup>
        </form>

        <DialogFooter className="sm:justify-between">
          {current ? (
            confirmDelete ? (
              <Button
                variant="ghost"
                className="min-h-11 text-danger hover:bg-danger-soft hover:text-danger"
                disabled={busy}
                onClick={remove}
              >
                {t("confirmDelete")}
              </Button>
            ) : (
              <Button
                variant="ghost"
                className="min-h-11 text-danger hover:bg-danger-soft hover:text-danger"
                disabled={busy}
                onClick={() => setConfirmDelete(true)}
              >
                {t("delete")}
              </Button>
            )
          ) : (
            <span />
          )}
          <div className="flex flex-col-reverse gap-2 sm:flex-row">
            <DialogClose asChild>
              <Button variant="outline" className="min-h-11">
                {t("cancel")}
              </Button>
            </DialogClose>
            <Button type="submit" form="promo-form" className="min-h-11" disabled={busy}>
              {current ? t("save") : t("add")}
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
