import { unlimitedProducts } from "@butiki/ui/lib/plans"
import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { useStepUp } from "../auth/use-step-up"
import { addPrice, listPlans, PlansError, setAvailability, type Plan, type PlanList } from "./plans-api"
import { earliestDate, toMinor } from "./price-input"

const CONTROL =
  "min-h-11 min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

const ERRORS = {
  "auth.reauthentication-required": "reauthenticate",
  "plans.change-invalid": "invalid",
  "plans.notice-too-short": "notice",
  "plans.price-exists": "priceExists",
  "plans.no-price": "noPrice",
  "plans.default-plan": "defaultPlan",
} as const

function Failure({ error }: { error: unknown }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.plans.errors" })
  const code = error instanceof PlansError ? (error.code ?? "") : ""
  const known = code in ERRORS ? ERRORS[code as keyof typeof ERRORS] : undefined
  const key = known ?? (error instanceof PlansError && error.status === 403 ? "forbidden" : "generic")
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{t(key)}</AlertDescription>
    </Alert>
  )
}

/** Offres et tarifs : le support consulte, l'administrateur annonce un prix ou ouvre la vente d'une offre. */
export function PlansPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.plans" })
  const plans = useQuery({ queryKey: ["plans"], queryFn: listPlans })

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {plans.isPending && <p role="status">{t("loading")}</p>}
      {plans.isError && <Failure error={plans.error} />}
      {plans.isSuccess && (
        <>
          <p className="max-w-3xl text-sm text-muted-foreground">
            {t("intro", { trial: plans.data.trialDays, notice: plans.data.noticeDays })}
          </p>
          {plans.data.plans.map((plan) => (
            <PlanSection key={plan.code} plan={plan} list={plans.data} />
          ))}
        </>
      )}
    </div>
  )
}

/** Remplace l'offre changée dans la liste déjà chargée. */
function useStore() {
  const client = useQueryClient()
  return (changed: Plan) =>
    client.setQueryData<PlanList>(
      ["plans"],
      (list) => list && { ...list, plans: list.plans.map((p) => (p.code === changed.code ? changed : p)) },
    )
}

function PlanSection({ plan, list }: { plan: Plan; list: PlanList }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.plans" })
  const isAdmin = useIsAdmin()
  const title = `plan-${plan.code}`
  // Les dates d'effet sont fixées à minuit UTC.
  const day = (iso: string) => new Date(iso).toLocaleDateString(i18n.language, { dateStyle: "long", timeZone: "UTC" })

  return (
    <section aria-labelledby={title} className="flex min-w-0 flex-col gap-4 rounded-xl border p-4">
      <div className="flex flex-wrap items-center gap-3">
        <h2 id={title} className="text-xl font-semibold">
          {plan.name}
        </h2>
        <Badge variant={plan.active ? "success" : "neutral"}>{t(plan.active ? "active" : "inactive")}</Badge>
      </div>
      <ul className="flex flex-wrap gap-x-6 gap-y-1 text-sm">
        <li>
          {unlimitedProducts(plan.maxProducts) ? t("productsUnlimited") : t("products", { count: plan.maxProducts })}
        </li>
        <li>{plan.maxStaff == null ? t("noStaffLimit") : t("staff", { count: plan.maxStaff })}</li>
        <li>{t("period", { count: plan.periodMonths })}</li>
      </ul>
      <p className="text-sm break-words">
        {plan.features.length === 0
          ? t("noFeature")
          : t("features", {
              list: plan.features.map((f) => t(`feature.${f}`, { defaultValue: f })).join(", "),
            })}
      </p>
      {plan.prices.length === 0 ? (
        <p className="text-sm">{t("noPrice")}</p>
      ) : (
        <div className="min-w-0 overflow-x-auto">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t("columns.currency")}</TableHead>
                <TableHead>{t("columns.amount")}</TableHead>
                <TableHead>{t("columns.from")}</TableHead>
                <TableHead>{t("columns.state")}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {plan.prices.map((price) => (
                <TableRow key={`${price.currency}-${price.validFrom}`}>
                  <TableCell>{price.currency}</TableCell>
                  <TableCell>{formatMoney(price.amount, price.currency)}</TableCell>
                  <TableCell>{day(price.validFrom)}</TableCell>
                  <TableCell>{t(price.upcoming ? "upcoming" : "inForce")}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
      )}
      {isAdmin && (
        <>
          <PriceForm plan={plan} list={list} />
          <AvailabilityForm plan={plan} />
        </>
      )}
    </section>
  )
}

function PriceForm({ plan, list }: { plan: Plan; list: PlanList }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.plans.price" })
  const stepUp = useStepUp()
  const store = useStore()
  const [currency, setCurrency] = useState(list.currencies[0]?.code ?? "")
  const [amount, setAmount] = useState("")
  const [date, setDate] = useState("")
  const [reason, setReason] = useState("")
  const [confirming, setConfirming] = useState(false)

  const first = !plan.prices.some((p) => p.currency === currency)
  const minor = toMinor(amount, list.currencies.find((c) => c.code === currency)?.exponent ?? 0)
  const min = earliestDate(list.noticeDays, first)
  const ready = minor !== null && (first || date >= min) && (!date || date >= min) && reason.trim().length >= 3
  const validFrom = date ? `${date}T00:00:00Z` : undefined

  const adding = useMutation({
    mutationFn: () => stepUp(() => addPrice(plan.code, { currency, amount: minor!, validFrom, reason })),
    onSuccess: (changed) => {
      store(changed)
      setAmount("")
      setDate("")
      setReason("")
    },
    onSettled: () => setConfirming(false),
  })

  // Toute modification annule la confirmation : on confirme exactement ce qui est affiché.
  const edit = (set: (value: string) => void) => (e: { target: { value: string } }) => {
    set(e.target.value)
    setConfirming(false)
  }

  return (
    <form
      aria-label={t("title", { plan: plan.name })}
      className="flex min-w-0 flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (confirming) adding.mutate()
        else setConfirming(true)
      }}
    >
      <h3 className="font-semibold">{t("heading")}</h3>
      <div className="flex min-w-0 flex-wrap items-end gap-3">
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("currency")}
          <select className={CONTROL} value={currency} onChange={edit(setCurrency)}>
            {list.currencies.map((c) => (
              <option key={c.code} value={c.code}>
                {c.code}
              </option>
            ))}
          </select>
        </label>
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("amount")}
          <input className={CONTROL} inputMode="decimal" autoComplete="off" value={amount} onChange={edit(setAmount)} />
        </label>
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("from")}
          <input type="date" className={CONTROL} min={min} value={date} onChange={edit(setDate)} />
        </label>
        <label className="flex min-w-0 grow flex-col gap-1 text-sm font-medium">
          {t("reason")}
          <input type="text" className={CONTROL} maxLength={500} value={reason} onChange={edit(setReason)} />
        </label>
      </div>
      <p className="text-xs text-muted-foreground">
        {first ? t("firstHint") : t("noticeHint", { count: list.noticeDays })}
      </p>
      {confirming && minor !== null && (
        <p role="status" className="text-sm">
          {date
            ? t("confirmFrom", {
                amount: formatMoney(minor, currency),
                date: new Date(validFrom!).toLocaleDateString(i18n.language, { dateStyle: "long", timeZone: "UTC" }),
              })
            : t("confirmNow", { amount: formatMoney(minor, currency) })}
        </p>
      )}
      <Button type="submit" variant="outline" className="min-h-11 self-start" disabled={!ready || adding.isPending}>
        {confirming ? t("confirm") : t("submit")}
      </Button>
      {adding.isError && <Failure error={adding.error} />}
    </form>
  )
}

function AvailabilityForm({ plan }: { plan: Plan }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.plans.availability" })
  const stepUp = useStepUp()
  const store = useStore()
  const [reason, setReason] = useState("")
  const [confirming, setConfirming] = useState(false)
  const changing = useMutation({
    mutationFn: () => stepUp(() => setAvailability(plan.code, !plan.active, reason)),
    onSuccess: (changed) => {
      store(changed)
      setReason("")
    },
    onSettled: () => setConfirming(false),
  })

  return (
    <form
      aria-label={t("title", { plan: plan.name })}
      className="flex min-w-0 flex-wrap items-end gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (confirming) changing.mutate()
        else setConfirming(true)
      }}
    >
      <label className="flex min-w-0 grow flex-col gap-1 text-sm font-medium">
        {t("reason")}
        <input
          type="text"
          className={CONTROL}
          maxLength={500}
          value={reason}
          onChange={(e) => {
            setReason(e.target.value)
            setConfirming(false)
          }}
        />
      </label>
      <Button
        type="submit"
        variant="outline"
        className="min-h-11"
        disabled={reason.trim().length < 3 || changing.isPending}
      >
        {confirming ? t(plan.active ? "confirmWithdraw" : "confirmOffer") : t(plan.active ? "withdraw" : "offer")}
      </Button>
      {changing.isError && (
        <div className="w-full">
          <Failure error={changing.error} />
        </div>
      )}
    </form>
  )
}
