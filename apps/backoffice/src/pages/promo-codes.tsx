import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardAction, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { toast } from "@butiki/ui/components/ui/sonner"
import { formatMoney } from "@butiki/ui/lib/utils"
import { PencilEdit02Icon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { useCurrentShop } from "../products/use-shop"
import { PromoDialog } from "../promo-codes/promo-dialog"
import {
  activatePromoCode,
  deactivatePromoCode,
  FILTERS,
  listPromoCodes,
  type Filter,
  type PromoCode,
  type PromoStatus,
} from "../promo-codes/promo-api"
import { SHOP_WIZARD } from "./sign-up"

type Loaded = { kind: "loading" } | { kind: "error" } | { kind: "ready"; codes: PromoCode[] }

const TONE: Record<PromoStatus, "success" | "info" | "neutral" | "warning"> = {
  ACTIVE: "success",
  SCHEDULED: "info",
  EXPIRED: "neutral",
  INACTIVE: "warning",
}

/** Codes promo : liste filtrable, création, modification, activation. */
export function PromoCodesPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.promo" })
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
      {shop.kind === "ready" && <PromoCodes shopId={shop.shop.id!} />}
    </div>
  )
}

function PromoCodes({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.promo" })
  const [filter, setFilter] = useState<Filter>("all")
  const [state, setState] = useState<Loaded>({ kind: "loading" })
  const [reload, setReload] = useState(0)
  const [edit, setEdit] = useState<PromoCode | "new" | null>(null)
  const [busyId, setBusyId] = useState<string>()

  useEffect(() => {
    let active = true
    listPromoCodes(shopId, filter)
      .then((codes) => active && setState({ kind: "ready", codes }))
      .catch(() => active && setState({ kind: "error" }))
    return () => {
      active = false
    }
  }, [shopId, filter, reload])

  const refresh = () => setReload((n) => n + 1)
  const date = (iso: string) => new Date(iso).toLocaleString(i18n.language, { dateStyle: "medium", timeStyle: "short" })

  async function toggle(promo: PromoCode) {
    setBusyId(promo.id)
    try {
      await (promo.active ? deactivatePromoCode(shopId, promo.id) : activatePromoCode(shopId, promo.id))
      toast.success(t(promo.active ? "list.deactivated" : "list.activated", { code: promo.code }))
      refresh()
    } catch {
      toast.error(t("errors.generic"))
    } finally {
      setBusyId(undefined)
    }
  }

  function value(promo: PromoCode) {
    if (promo.kind === "FIXED") return formatMoney(promo.amountOff ?? 0, promo.currency)
    const base = t("list.percent", { percent: promo.percentOff })
    return promo.maxDiscountAmount
      ? `${base}, ${t("list.capped", { amount: formatMoney(promo.maxDiscountAmount, promo.currency) })}`
      : base
  }

  function period(promo: PromoCode) {
    if (promo.endsAt) return t("list.period", { from: date(promo.startsAt), to: date(promo.endsAt) })
    return t("list.since", { from: date(promo.startsAt) })
  }

  return (
    <>
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle>{t("list.title")}</CardTitle>
          <CardDescription>{t("list.description")}</CardDescription>
          <CardAction>
            <Button className="min-h-11" onClick={() => setEdit("new")}>
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
              <span className="hidden sm:inline">{t("list.add")}</span>
              <span className="sm:hidden">{t("list.addShort")}</span>
            </Button>
          </CardAction>
        </CardHeader>

        <div
          role="group"
          aria-label={t("filters.label")}
          className="flex flex-wrap gap-2 border-t border-border/70 px-6 py-3"
        >
          {FILTERS.map((id) => (
            <Button
              key={id}
              variant={filter === id ? "secondary" : "outline"}
              aria-pressed={filter === id}
              className="min-h-11 rounded-full"
              onClick={() => setFilter(id)}
            >
              {t(`filters.${id}`)}
            </Button>
          ))}
        </div>

        {state.kind === "loading" && (
          <p className="border-t border-border/70 px-6 py-8 text-center text-sm text-muted-foreground">
            {t("loading")}
          </p>
        )}
        {state.kind === "error" && (
          <div role="alert" className="flex flex-col items-start gap-2 border-t border-border/70 px-6 py-6">
            <p className="text-danger">{t("errors.generic")}</p>
            <Button variant="outline" className="min-h-11" onClick={refresh}>
              {t("retry")}
            </Button>
          </div>
        )}
        {state.kind === "ready" &&
          (state.codes.length ? (
            <ul className="border-t border-border/70">
              {state.codes.map((promo) => (
                <li
                  key={promo.id}
                  className="flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-border/70 px-6 py-4 last:border-0"
                >
                  <div className="flex min-w-0 flex-1 basis-64 flex-col gap-1">
                    <span className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-base font-semibold">{promo.code}</span>
                      <Badge variant={TONE[promo.status]} className="h-6 rounded-full text-[12px]">
                        {t(`status.${promo.status}`)}
                      </Badge>
                    </span>
                    <span className="text-sm">
                      <span className="font-medium tabular">
                        {t("list.kindValue", { kind: t(`kinds.${promo.kind}`), value: value(promo) })}
                      </span>
                    </span>
                    <span className="text-sm text-muted-foreground">
                      {promo.minOrderAmount > 0 &&
                        `${t("list.min", { amount: formatMoney(promo.minOrderAmount, promo.currency) })} · `}
                      {period(promo)}
                    </span>
                  </div>
                  <span
                    className="text-sm tabular"
                    aria-label={t("list.usesLabel", {
                      used: promo.usedCount,
                      max: promo.maxUses ?? t("list.unlimited"),
                    })}
                  >
                    <span aria-hidden>
                      {promo.usedCount} / {promo.maxUses ?? "∞"}
                    </span>
                  </span>
                  <div className="flex items-center gap-1">
                    <Button
                      variant="outline"
                      className="min-h-11"
                      disabled={busyId === promo.id}
                      aria-label={t(promo.active ? "list.deactivate" : "list.activate", { code: promo.code })}
                      onClick={() => toggle(promo)}
                    >
                      {t(promo.active ? "list.deactivateShort" : "list.activateShort")}
                    </Button>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="size-11"
                      aria-label={t("list.edit", { code: promo.code })}
                      onClick={() => setEdit(promo)}
                    >
                      <HugeiconsIcon icon={PencilEdit02Icon} strokeWidth={2} />
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          ) : (
            <p className="border-t border-border/70 px-6 py-8 text-center text-sm text-muted-foreground">
              {t(filter === "all" ? "list.empty" : "list.emptyFiltered")}
            </p>
          ))}
      </Card>

      <PromoDialog shopId={shopId} promo={edit} onClose={() => setEdit(null)} onChanged={refresh} />
    </>
  )
}
