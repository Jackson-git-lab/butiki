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
import { toast } from "@butiki/ui/components/ui/sonner"
import { Switch } from "@butiki/ui/components/ui/switch"
import { Delete02Icon, PencilEdit02Icon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { AuthError } from "../auth/auth-api"
import {
  createPickupPoint,
  deletePickupPoint,
  listPickupPoints,
  updatePickupPoint,
  type PickupPoint,
} from "./delivery-api"

const MAX_POINTS = 10

type Loaded = { kind: "loading" } | { kind: "error" } | { kind: "plan" } | { kind: "ready"; points: PickupPoint[] }

const problemCode = (err: unknown) =>
  err instanceof AuthError && err.failure.kind === "problem" ? err.failure.code : null

/** Points de retrait (offre Business) : liste, ajout et modification. */
export function PickupPointsCard({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.delivery.points" })
  const [state, setState] = useState<Loaded>({ kind: "loading" })
  const [edit, setEdit] = useState<PickupPoint | "new" | null>(null)

  useEffect(() => {
    let active = true
    listPickupPoints(shopId)
      .then((points) => active && setState({ kind: "ready", points }))
      .catch((err) => active && setState({ kind: problemCode(err) === "plan.feature-unavailable" ? "plan" : "error" }))
    return () => {
      active = false
    }
  }, [shopId])

  if (state.kind === "loading") return null
  const points = state.kind === "ready" ? state.points : []
  const setPoints = (next: PickupPoint[]) => setState({ kind: "ready", points: next })

  return (
    <Card className="gap-0 pb-0">
      <CardHeader className="pb-4">
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
        {state.kind === "ready" && points.length < MAX_POINTS && (
          <CardAction>
            <Button variant="outline" onClick={() => setEdit("new")}>
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
              {t("add")}
            </Button>
          </CardAction>
        )}
      </CardHeader>
      {state.kind === "plan" && (
        <CardContent className="flex flex-wrap items-center justify-between gap-3 border-t border-border/70 py-6 text-sm">
          <p className="text-muted-foreground">{t("plan")}</p>
          <Link to="/offres" className="font-medium underline underline-offset-4">
            {t("seePlans")}
          </Link>
        </CardContent>
      )}
      {state.kind === "error" && (
        <p role="alert" className="border-t border-border/70 px-6 py-6 text-sm text-danger">
          {t("errors.generic")}
        </p>
      )}
      {state.kind === "ready" && points.length === 0 && (
        <p className="border-t border-border/70 px-6 py-8 text-center text-sm text-muted-foreground">{t("empty")}</p>
      )}
      {points.length > 0 && (
        <ul className="border-t border-border/70">
          {points.map((point) => (
            <li key={point.id} className="flex items-start gap-3 border-b border-border/70 px-6 py-4 last:border-0">
              <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                <span className="font-medium">
                  {point.name}
                  {!point.active && <span className="font-normal text-muted-foreground"> · {t("hidden")}</span>}
                </span>
                <span className="text-sm text-muted-foreground">
                  {[point.address, point.area].filter(Boolean).join(", ")}
                </span>
                <span className="text-xs text-muted-foreground">
                  {[point.hours, point.phone].filter(Boolean).join(" · ")}
                </span>
              </div>
              <Button
                variant="ghost"
                size="icon"
                className="size-9 shrink-0"
                aria-label={t("edit", { name: point.name })}
                onClick={() => setEdit(point)}
              >
                <HugeiconsIcon icon={PencilEdit02Icon} strokeWidth={2} />
              </Button>
            </li>
          ))}
        </ul>
      )}
      {edit && (
        <PointDialog
          shopId={shopId}
          point={edit === "new" ? null : edit}
          onClose={() => setEdit(null)}
          onSaved={(saved) =>
            setPoints(
              points.some((p) => p.id === saved.id)
                ? points.map((p) => (p.id === saved.id ? saved : p))
                : [...points, saved],
            )
          }
          onDeleted={(id) => setPoints(points.filter((p) => p.id !== id))}
        />
      )}
    </Card>
  )
}

const TEXT_FIELDS = [
  { key: "name", max: 60 },
  { key: "area", max: 60 },
  { key: "address", max: 200 },
  { key: "hours", max: 120 },
  { key: "phone", max: 20 },
] as const

function PointDialog({
  shopId,
  point,
  onClose,
  onSaved,
  onDeleted,
}: {
  shopId: string
  point: PickupPoint | null
  onClose: () => void
  onSaved: (point: PickupPoint) => void
  onDeleted: (pointId: string) => void
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.delivery.points" })
  const [values, setValues] = useState({
    name: point?.name ?? "",
    area: point?.area ?? "",
    address: point?.address ?? "",
    hours: point?.hours ?? "",
    phone: point?.phone ?? "",
  })
  const [active, setActive] = useState(point?.active ?? true)
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const errors: Partial<Record<keyof typeof values, string>> = {
    name: values.name.trim() ? undefined : t("errors.name"),
    address: values.address.trim() ? undefined : t("errors.address"),
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setTried(true)
    if (errors.name || errors.address) return
    setBusy(true)
    const body = { ...values, active }
    try {
      onSaved(point ? await updatePickupPoint(shopId, point.id, body) : await createPickupPoint(shopId, body))
      toast.success(point ? t("updated") : t("added"))
      onClose()
    } catch (err) {
      const code = problemCode(err)
      toast.error(
        code === "delivery.invalid"
          ? t("errors.invalid")
          : code === "delivery.too-many-pickup-points"
            ? t("errors.tooMany")
            : t("errors.generic"),
      )
    } finally {
      setBusy(false)
    }
  }

  async function remove() {
    if (!point) return
    setBusy(true)
    try {
      await deletePickupPoint(shopId, point.id)
      onDeleted(point.id)
      toast(t("deleted", { name: point.name }))
      onClose()
    } catch {
      toast.error(t("errors.generic"))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{point ? t("editTitle") : t("addTitle")}</DialogTitle>
          <DialogDescription>{t("dialogDescription")}</DialogDescription>
        </DialogHeader>
        <form id="pickup-point-form" noValidate onSubmit={submit}>
          <FieldGroup className="gap-4">
            {TEXT_FIELDS.map(({ key, max }) => {
              const error = tried ? errors[key] : undefined
              return (
                <Field key={key} data-invalid={!!error || undefined}>
                  <FieldLabel htmlFor={`point-${key}`}>{t(key)}</FieldLabel>
                  <Input
                    id={`point-${key}`}
                    maxLength={max}
                    value={values[key]}
                    onChange={(e) => setValues((current) => ({ ...current, [key]: e.target.value }))}
                    aria-invalid={!!error || undefined}
                  />
                  {error ? (
                    <FieldError>{error}</FieldError>
                  ) : (
                    key !== "name" && key !== "address" && <FieldDescription>{t("optional")}</FieldDescription>
                  )}
                </Field>
              )
            })}
            <div className="flex items-center justify-between gap-4">
              <label htmlFor="point-active" className="text-sm font-medium">
                {t("active")}
              </label>
              <Switch id="point-active" checked={active} onCheckedChange={setActive} />
            </div>
          </FieldGroup>
        </form>
        <DialogFooter className="sm:justify-between">
          {point ? (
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
            <Button type="submit" form="pickup-point-form" disabled={busy}>
              {t("save")}
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
