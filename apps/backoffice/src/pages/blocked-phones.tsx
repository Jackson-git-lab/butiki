import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent } from "@butiki/ui/components/ui/card"
import { Input } from "@butiki/ui/components/ui/input"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { toast } from "@butiki/ui/components/ui/sonner"
import { ArrowLeft01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import {
  blockedErrorKey,
  blockPhone,
  listBlockedPhones,
  unblockPhone,
  type BlockedErrorKey,
  type BlockedPhone,
  type BlockedPhonePage,
} from "../customers/blocked-phones-api"
import { formatDate } from "../orders/order-errors"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

type Loaded =
  { kind: "loading" } | { kind: "error"; message: BlockedErrorKey } | { kind: "ready"; page: BlockedPhonePage }

/** Numéros dont la boutique refuse les commandes : ajout et déblocage. */
export function BlockedPhonesPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <Link
        to="/clients"
        className="inline-flex min-h-11 items-center gap-1 self-start text-sm text-muted-foreground hover:text-foreground"
      >
        <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" />
        {t("detail.back")}
      </Link>
      <h1 className="text-3xl font-semibold tracking-tight">{t("blocked.title")}</h1>
      <p className="text-sm text-muted-foreground">{t("blocked.intro")}</p>
      {shop.kind === "loading" && <Skeleton className="h-40 w-full rounded-xl" aria-busy="true" />}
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
      {shop.kind === "ready" && <BlockedList shopId={shop.shop.id!} />}
    </div>
  )
}

function BlockedList({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const [page, setPage] = useState(0)
  const [state, setState] = useState<Loaded>({ kind: "loading" })
  const [reload, setReload] = useState(0)
  const [phone, setPhone] = useState("")
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<BlockedErrorKey | null>(null)

  useEffect(() => {
    let active = true
    listBlockedPhones(shopId, page)
      .then((loaded) => {
        if (!active) return
        // La dernière ligne d'une page vient d'être débloquée : revenir à la précédente.
        if (page > 0 && loaded.items.length === 0) setPage(page - 1)
        else setState({ kind: "ready", page: loaded })
      })
      .catch((err) => active && setState({ kind: "error", message: blockedErrorKey(err) }))
    return () => {
      active = false
    }
  }, [shopId, page, reload])

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setFailure(null)
    try {
      await action()
      setReload((n) => n + 1)
    } catch (error) {
      setFailure(blockedErrorKey(error))
    } finally {
      setBusy(false)
    }
  }

  function add(event: FormEvent) {
    event.preventDefault()
    void run(async () => {
      await blockPhone(shopId, phone)
      setPhone("")
      setPage(0)
      toast.success(t("blocked.blocked"))
    })
  }

  const unblock = (block: BlockedPhone) =>
    run(async () => {
      await unblockPhone(shopId, block.id)
      toast.success(t("blocked.unblocked"))
    })

  const ready = state.kind === "ready" ? state.page : null

  return (
    <>
      <form onSubmit={add} className="flex flex-col gap-1.5">
        <label htmlFor="blocked-phone" className="text-sm font-medium">
          {t("blocked.phone")}
        </label>
        <div className="flex gap-2">
          <Input
            id="blocked-phone"
            type="tel"
            inputMode="tel"
            required
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            aria-describedby="blocked-phone-hint"
            className="min-h-11"
          />
          <Button type="submit" className="min-h-11" disabled={busy}>
            {busy ? t("blocked.adding") : t("blocked.add")}
          </Button>
        </div>
        <p id="blocked-phone-hint" className="text-sm text-muted-foreground">
          {t("blocked.phoneHint")}
        </p>
      </form>
      {failure && (
        <p role="alert" className="text-sm text-danger">
          {t(failure)}
        </p>
      )}

      {state.kind === "loading" && (
        <div role="status" aria-busy="true" aria-label={t("loading")}>
          <Skeleton className="h-14 w-full rounded-xl" />
        </div>
      )}
      {state.kind === "error" && (
        <div role="alert" className="flex flex-col items-start gap-2">
          <p className="text-danger">{t(state.message)}</p>
          <Button variant="outline" className="min-h-11" onClick={() => setReload((n) => n + 1)}>
            {t("retry")}
          </Button>
        </div>
      )}
      {ready && ready.items.length === 0 && <p className="text-sm text-muted-foreground">{t("blocked.empty")}</p>}
      {ready && ready.items.length > 0 && (
        <Card>
          <CardContent>
            <ul className="flex flex-col divide-y divide-border/70" aria-label={t("blocked.title")}>
              {ready.items.map((block) => (
                <li key={block.id} className="flex items-center justify-between gap-3 py-3 first:pt-0 last:pb-0">
                  <span className="flex min-w-0 flex-col gap-0.5">
                    <span className="text-sm font-medium tabular">{block.phone}</span>
                    <span className="text-xs text-muted-foreground">
                      {t("blocked.since", { date: formatDate(block.createdAt, i18n.language) })}
                    </span>
                  </span>
                  <Button
                    variant="outline"
                    className="min-h-11"
                    disabled={busy}
                    aria-label={t("blocked.unblockLabel", { phone: block.phone })}
                    onClick={() => void unblock(block)}
                  >
                    {t("blocked.unblock")}
                  </Button>
                </li>
              ))}
            </ul>
          </CardContent>
        </Card>
      )}
      {ready && ready.totalPages > 1 && (
        <nav className="flex items-center justify-center gap-3" aria-label={t("pagination")}>
          <Button variant="outline" className="min-h-11" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            {t("previous")}
          </Button>
          <span className="text-sm text-muted-foreground tabular-nums">
            {t("pageOf", { page: page + 1, total: ready.totalPages })}
          </span>
          <Button
            variant="outline"
            className="min-h-11"
            disabled={page + 1 >= ready.totalPages}
            onClick={() => setPage((p) => p + 1)}
          >
            {t("next")}
          </Button>
        </nav>
      )}
    </>
  )
}
