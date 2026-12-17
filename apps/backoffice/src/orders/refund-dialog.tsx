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
import { RadioGroup, RadioGroupItem } from "@butiki/ui/components/ui/radio-group"
import { toast } from "@butiki/ui/components/ui/sonner"
import { getCountry } from "@butiki/ui/lib/countries"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { AmountInput } from "../amount-input"
import { AuthError } from "../auth/auth-api"
import { failureKey, isStale } from "./order-errors"
import type { OrderDetail } from "./orders-api"
import { refundOrder, type RefundMode } from "./refunds-api"

type Props = {
  shopId: string
  order: OrderDetail
  modes: RefundMode[]
  onClose: () => void
  onRefunded: (order: OrderDetail, mode: RefundMode) => void
  /** La commande a changé entre-temps : à relire. */
  onStale: () => void
}

/** Saisie puis confirmation d'un remboursement : rien n'est envoyé avant la seconde étape. */
export function RefundDialog({ shopId, order, modes, onClose, onRefunded, onStale }: Props) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const [mode, setMode] = useState<RefundMode>(modes[0]!)
  const [amount, setAmount] = useState<number | null>(order.totalAmount)
  // L'API compare au jour UTC.
  const today = new Date().toISOString().slice(0, 10)
  const [declaredOn, setDeclaredOn] = useState(today)
  const [confirming, setConfirming] = useState(false)
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()

  const money = (value: number) => formatMoney(value, order.currency)
  const declared = mode === "DECLARED_BY_MERCHANT"
  const amountInvalid = declared && (amount === null || amount <= 0 || amount > order.totalAmount)
  const dateInvalid = declared && (!declaredOn || declaredOn > today)
  const day = () => new Date(`${declaredOn}T00:00:00Z`).toLocaleDateString(i18n.language, { timeZone: "UTC" })

  const next = (event: FormEvent) => {
    event.preventDefault()
    setTried(true)
    setError(undefined)
    if (!amountInvalid && !dateInvalid) setConfirming(true)
  }

  const send = async () => {
    setBusy(true)
    setError(undefined)
    try {
      const updated = await refundOrder(shopId, order.id, declared ? { mode, amount: amount!, declaredOn } : { mode })
      toast.success(t(declared ? "refund.declaredToast" : "refund.requestedToast"))
      onRefunded(updated, mode)
    } catch (e) {
      const code = e instanceof AuthError && e.failure.kind === "problem" ? e.failure.code : undefined
      if (isStale(e)) {
        toast.error(t(failureKey(e)))
        onStale()
        return
      }
      if (code === "auth.forbidden") setError(t("refund.errors.ownerOnly"))
      else if (code === "order.invalid") setError(t("refund.errors.invalid"))
      else setError(t(failureKey(e, "refund.errors.generic")))
      setBusy(false)
    }
  }

  return (
    <Dialog open onOpenChange={(open) => !open && !busy && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{t(confirming ? "refund.confirmTitle" : "refund.title", { number: order.number })}</DialogTitle>
          <DialogDescription>
            {confirming
              ? declared
                ? t("refund.confirmDeclared", { amount: money(amount!), date: day() })
                : t("refund.confirmTransfer", { amount: money(order.totalAmount) })
              : t("refund.intro")}
          </DialogDescription>
        </DialogHeader>
        {order.paymentMethod !== "CASH_ON_DELIVERY" && (
          <p className="text-sm font-medium">{t("refund.feesNotReturned")}</p>
        )}
        {error && (
          <p role="alert" className="text-sm text-danger">
            {error}
          </p>
        )}
        {confirming ? (
          <DialogFooter>
            <Button variant="outline" disabled={busy} onClick={() => setConfirming(false)}>
              {t("refund.edit")}
            </Button>
            <Button variant="destructive" disabled={busy} onClick={() => void send()}>
              {busy ? t("refund.sending") : t("refund.confirm")}
            </Button>
          </DialogFooter>
        ) : (
          <form className="flex flex-col gap-4" onSubmit={next} noValidate>
            {modes.length > 1 && (
              <RadioGroup
                value={mode}
                onValueChange={(value: string) => setMode(value as RefundMode)}
                aria-label={t("refund.modeLabel")}
              >
                {modes.map((value) => (
                  <label key={value} htmlFor={`refund-${value}`} className="flex gap-3 text-sm">
                    <RadioGroupItem id={`refund-${value}`} value={value} className="mt-0.5" />
                    <span className="flex flex-col gap-0.5">
                      <span className="font-medium">{t(`refund.mode.${value}`)}</span>
                      <span className="text-muted-foreground">{t(`refund.modeHint.${value}`)}</span>
                    </span>
                  </label>
                ))}
              </RadioGroup>
            )}
            {declared ? (
              <FieldGroup>
                <Field data-invalid={tried && amountInvalid}>
                  <FieldLabel htmlFor="refund-amount">{t("refund.amount")}</FieldLabel>
                  <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                    <AmountInput
                      id="refund-amount"
                      className="tabular"
                      value={amount}
                      onChange={setAmount}
                      aria-invalid={tried && amountInvalid}
                    />
                    <InputGroupAddon align="inline-end">
                      <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
                    </InputGroupAddon>
                  </InputGroup>
                  <FieldDescription>{t("refund.amountHint", { max: money(order.totalAmount) })}</FieldDescription>
                  {tried && amountInvalid && <FieldError>{t("refund.errors.amount")}</FieldError>}
                </Field>
                <Field data-invalid={tried && dateInvalid}>
                  <FieldLabel htmlFor="refund-date">{t("refund.date")}</FieldLabel>
                  <Input
                    id="refund-date"
                    type="date"
                    max={today}
                    value={declaredOn}
                    onChange={(e) => setDeclaredOn(e.target.value)}
                    aria-invalid={tried && dateInvalid}
                  />
                  {tried && dateInvalid && <FieldError>{t("refund.errors.date")}</FieldError>}
                </Field>
              </FieldGroup>
            ) : (
              <p className="text-sm">{t("refund.transferAmount", { amount: money(order.totalAmount) })}</p>
            )}
            <DialogFooter>
              <DialogClose asChild>
                <Button type="button" variant="outline">
                  {t("refund.cancel")}
                </Button>
              </DialogClose>
              <Button type="submit">{t("refund.continue")}</Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  )
}
