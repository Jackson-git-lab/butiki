import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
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
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "@butiki/ui/components/ui/input-group"
import { toast } from "@butiki/ui/components/ui/sonner"
import { Switch } from "@butiki/ui/components/ui/switch"
import { getCountry } from "@butiki/ui/lib/countries"
import { formatFCFA, parseAmount } from "@butiki/ui/lib/utils"
import { Delete02Icon, Location01Icon, PencilEdit02Icon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { AuthError } from "../auth/auth-api"
import {
  areaKey,
  createZone,
  deleteZone,
  getDelivery,
  saveOptions,
  splitAreas,
  updateZone,
  type Delivery,
  type Zone,
} from "../delivery/delivery-api"
import { useCurrentShop } from "../products/use-shop"
import { legalInfo } from "../settings/settings-api"
import { SHOP_WIZARD } from "./sign-up"

const group = new Intl.NumberFormat("fr-FR")

type Loaded = { kind: "loading" } | { kind: "error" } | { kind: "ready"; delivery: Delivery }

/** Livraison : zones et frais par commune, livraison offerte, retrait, paiement à la livraison. */
export function DeliveryPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.delivery" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {shop.kind === "loading" && <p className="text-muted-foreground">{t("loading")}</p>}
      {shop.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("errors.generic")}
        </p>
      )}
      {shop.kind === "no-shop" && (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      )}
      {shop.kind === "ready" && <DeliverySettings shopId={shop.shop.id!} />}
    </div>
  )
}

function DeliverySettings({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.delivery" })
  const [state, setState] = useState<Loaded>({ kind: "loading" })
  const [edit, setEdit] = useState<Zone | "new" | null>(null)
  const [address, setAddress] = useState<string>()

  useEffect(() => {
    let active = true
    getDelivery(shopId)
      .then((delivery) => active && setState({ kind: "ready", delivery }))
      .catch(() => active && setState({ kind: "error" }))
    // Adresse du retrait : celle des informations légales, si elles sont déjà saisies.
    legalInfo(shopId)
      .then((legal) => active && setAddress(legal?.address))
      .catch(() => undefined)
    return () => {
      active = false
    }
  }, [shopId])

  if (state.kind === "loading") return <p className="text-muted-foreground">{t("loading")}</p>
  if (state.kind === "error")
    return (
      <p role="alert" className="text-danger">
        {t("errors.generic")}
      </p>
    )

  const { delivery } = state
  const setZones = (zones: Zone[]) => setState({ kind: "ready", delivery: { ...delivery, zones } })

  return (
    <>
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle>{t("zones.title")}</CardTitle>
          <CardDescription>{t("zones.description")}</CardDescription>
          <CardAction>
            <Button onClick={() => setEdit("new")}>
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
              <span className="hidden sm:inline">{t("zones.add")}</span>
              <span className="sm:hidden">{t("zones.addShort")}</span>
            </Button>
          </CardAction>
        </CardHeader>
        {delivery.zones.length ? (
          <ul className="border-t border-border/70">
            {delivery.zones.map((zone) => (
              <li key={zone.id} className="flex items-start gap-3 border-b border-border/70 px-6 py-4 last:border-0">
                <span aria-hidden className="grid size-10 shrink-0 place-items-center rounded-xl bg-secondary">
                  <HugeiconsIcon icon={Location01Icon} strokeWidth={1.8} className="size-5" />
                </span>
                <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                  <span className="flex flex-wrap items-baseline justify-between gap-x-3">
                    <span className="font-medium">{zone.name}</span>
                    <span className="font-medium tabular">{formatFCFA(zone.feeAmount)}</span>
                  </span>
                  <span className="text-sm text-muted-foreground">{zone.areas.join(", ")}</span>
                  <span className="text-xs text-muted-foreground">{t("zones.delay", { delay: zone.delay })}</span>
                </div>
                <Button
                  variant="ghost"
                  size="icon"
                  className="size-9 shrink-0"
                  aria-label={t("zones.edit", { name: zone.name })}
                  onClick={() => setEdit(zone)}
                >
                  <HugeiconsIcon icon={PencilEdit02Icon} strokeWidth={2} />
                </Button>
              </li>
            ))}
          </ul>
        ) : (
          <p className="border-t border-border/70 px-6 py-8 text-center text-sm text-muted-foreground">
            {t("zones.empty")}
          </p>
        )}
      </Card>

      <OptionsForm shopId={shopId} delivery={delivery} address={address} />

      <ZoneDialog
        shopId={shopId}
        zone={edit}
        zones={delivery.zones}
        onClose={() => setEdit(null)}
        onSaved={(saved) => {
          const exists = delivery.zones.some((z) => z.id === saved.id)
          setZones(exists ? delivery.zones.map((z) => (z.id === saved.id ? saved : z)) : [...delivery.zones, saved])
        }}
        onDeleted={(id) => setZones(delivery.zones.filter((z) => z.id !== id))}
      />
    </>
  )
}

function OptionsForm({ shopId, delivery, address }: { shopId: string; delivery: Delivery; address?: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.delivery" })
  const [pickup, setPickup] = useState(delivery.pickup)
  const [cod, setCod] = useState(delivery.cashOnDelivery)
  const [freeFrom, setFreeFrom] = useState<number | null>(delivery.freeShippingFromAmount ?? null)
  const [saving, setSaving] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setSaving(true)
    try {
      await saveOptions(shopId, {
        pickup,
        cashOnDelivery: cod,
        freeShippingFromAmount: freeFrom && freeFrom > 0 ? freeFrom : undefined,
      })
      toast.success(t("saved"), { description: t("savedHint") })
    } catch (err) {
      const code = err instanceof AuthError && err.failure.kind === "problem" ? err.failure.code : null
      toast.error(code === "delivery.invalid" ? t("errors.freeFrom") : t("errors.generic"))
    } finally {
      setSaving(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-5">
      <div className="grid gap-5 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>{t("free.title")}</CardTitle>
            <CardDescription>{t("free.description")}</CardDescription>
          </CardHeader>
          <CardContent>
            <Field>
              <FieldLabel htmlFor="free-from">{t("free.from")}</FieldLabel>
              <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                <InputGroupInput
                  id="free-from"
                  inputMode="numeric"
                  className="tabular"
                  value={freeFrom == null ? "" : group.format(freeFrom)}
                  onChange={(e) => setFreeFrom(parseAmount(e.target.value))}
                />
                <InputGroupAddon align="inline-end">
                  <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
                </InputGroupAddon>
              </InputGroup>
              <FieldDescription>{t("free.hint")}</FieldDescription>
            </Field>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>{t("options.title")}</CardTitle>
          </CardHeader>
          <CardContent className="flex flex-col">
            <div className="flex items-start justify-between gap-4 border-b border-border/70 pb-4">
              <label htmlFor="pickup" className="flex flex-col gap-0.5">
                <span className="text-sm font-medium">{t("options.pickup")}</span>
                <span className="text-sm text-muted-foreground">
                  {address ? t("options.pickupAt", { address }) : t("options.pickupHint")}
                </span>
              </label>
              <Switch id="pickup" checked={pickup} onCheckedChange={setPickup} />
            </div>
            <div className="flex items-start justify-between gap-4 pt-4">
              <label htmlFor="cod" className="flex flex-col gap-0.5">
                <span className="text-sm font-medium">{t("options.cod")}</span>
                <span className="text-sm text-muted-foreground">{t("options.codHint")}</span>
              </label>
              <Switch id="cod" checked={cod} onCheckedChange={setCod} />
            </div>
          </CardContent>
        </Card>
      </div>
      <div className="flex justify-end">
        <Button type="submit" disabled={saving}>
          {t("save")}
        </Button>
      </div>
    </form>
  )
}

type DialogProps = {
  shopId: string
  zone: Zone | "new" | null
  zones: Zone[]
  onClose: () => void
  onSaved: (zone: Zone) => void
  onDeleted: (zoneId: string) => void
}

function ZoneDialog({ shopId, zone, zones, onClose, onSaved, onDeleted }: DialogProps) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.delivery.dialog" })
  const current = zone && zone !== "new" ? zone : null
  const [name, setName] = useState("")
  const [areas, setAreas] = useState("")
  const [fee, setFee] = useState<number | null>(null)
  const [delay, setDelay] = useState("")
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [seed, setSeed] = useState<Zone | "new" | null>(null)
  // Préremplir à l'ouverture.
  if (zone !== seed) {
    setSeed(zone)
    setName(current?.name ?? "")
    setAreas(current?.areas.join(", ") ?? "")
    setFee(current?.feeAmount ?? null)
    setDelay(current?.delay ?? "24 h")
    setTried(false)
  }

  const list = splitAreas(areas)
  const taken = list.filter((a) =>
    zones.some((z) => z.id !== current?.id && z.areas.some((b) => areaKey(b) === areaKey(a))),
  )
  const errors = {
    name: name.trim() ? null : t("errors.name"),
    areas: !list.length ? t("errors.areas") : taken.length ? t("errors.taken", { areas: taken.join(", ") }) : null,
    fee: fee == null ? t("errors.fee") : null,
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setTried(true)
    if (Object.values(errors).some(Boolean)) return
    setBusy(true)
    const body = { name: name.trim(), areas: list, feeAmount: fee!, delay: delay.trim() || "24 h" }
    try {
      const saved = current ? await updateZone(shopId, current.id, body) : await createZone(shopId, body)
      onSaved(saved)
      toast.success(current ? t("updated") : t("added"))
      onClose()
    } catch (err) {
      const code = err instanceof AuthError && err.failure.kind === "problem" ? err.failure.code : null
      toast.error(
        code === "delivery.area-taken"
          ? t("errors.takenServer")
          : code === "delivery.too-many-zones"
            ? t("errors.tooMany")
            : t("errors.generic"),
      )
    } finally {
      setBusy(false)
    }
  }

  async function remove() {
    if (!current) return
    setBusy(true)
    try {
      await deleteZone(shopId, current.id)
      onDeleted(current.id)
      toast(t("deleted", { name: current.name }))
      onClose()
    } catch {
      toast.error(t("errors.generic"))
    } finally {
      setBusy(false)
    }
  }

  const invalid = (key: keyof typeof errors) => (tried && !!errors[key]) || undefined

  return (
    <Dialog open={!!zone} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{current ? t("editTitle") : t("addTitle")}</DialogTitle>
          <DialogDescription>{t("description")}</DialogDescription>
        </DialogHeader>
        <form id="zone-form" noValidate onSubmit={submit}>
          <FieldGroup className="gap-4">
            <Field data-invalid={invalid("name")}>
              <FieldLabel htmlFor="z-name">{t("name")}</FieldLabel>
              <Input
                id="z-name"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder={t("namePlaceholder")}
                aria-invalid={invalid("name")}
              />
              {tried && errors.name && <FieldError>{errors.name}</FieldError>}
            </Field>
            <Field data-invalid={invalid("areas")}>
              <FieldLabel htmlFor="z-areas">{t("areas")}</FieldLabel>
              <Input
                id="z-areas"
                value={areas}
                onChange={(e) => setAreas(e.target.value)}
                placeholder={t("areasPlaceholder")}
                aria-invalid={invalid("areas")}
              />
              {tried && errors.areas ? (
                <FieldError>{errors.areas}</FieldError>
              ) : (
                <FieldDescription>{t("areasHint")}</FieldDescription>
              )}
            </Field>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field data-invalid={invalid("fee")}>
                <FieldLabel htmlFor="z-fee">{t("fee")}</FieldLabel>
                <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                  <InputGroupInput
                    id="z-fee"
                    inputMode="numeric"
                    className="tabular"
                    value={fee == null ? "" : group.format(fee)}
                    onChange={(e) => setFee(parseAmount(e.target.value))}
                    aria-invalid={invalid("fee")}
                  />
                  <InputGroupAddon align="inline-end">
                    <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
                  </InputGroupAddon>
                </InputGroup>
                {tried && errors.fee && <FieldError>{errors.fee}</FieldError>}
              </Field>
              <Field>
                <FieldLabel htmlFor="z-delay">{t("delay")}</FieldLabel>
                <Input id="z-delay" value={delay} onChange={(e) => setDelay(e.target.value)} />
              </Field>
            </div>
          </FieldGroup>
        </form>
        <DialogFooter className="sm:justify-between">
          {current ? (
            <Button
              variant="ghost"
              className="text-danger hover:bg-danger-soft hover:text-danger"
              disabled={busy}
              onClick={remove}
            >
              <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
              {t("delete")}
            </Button>
          ) : (
            <span />
          )}
          <div className="flex flex-col-reverse gap-2 sm:flex-row">
            <DialogClose asChild>
              <Button variant="outline">{t("cancel")}</Button>
            </DialogClose>
            <Button type="submit" form="zone-form" disabled={busy}>
              {current ? t("save") : t("add")}
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
