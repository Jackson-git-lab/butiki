import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@butiki/ui/components/ui/dialog"
import { Field, FieldDescription, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useCallback, useEffect, useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { listCategories } from "../products/products-api"
import { fromIso, toIso } from "../promo-codes/promo-api"
import { AdDialog, type Target } from "./ad-dialog"
import {
  deleteAd,
  LIMITS,
  listAds,
  MESSAGE_MAX,
  problemCode,
  reorderAds,
  saveAdSettings,
  TICKER_MAX,
  updateAd,
  type Ad,
  type AdKind,
  type Ads,
} from "./ads-api"
import { listTargetProducts } from "./targets-api"

type State = { kind: "loading" } | { kind: "error" } | { kind: "ready"; ads: Ads; readAt: number }

/** Publicités de la boutique : bannières, emplacements, bandeau et vente flash. */
export function AdsPanel({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.ads" })
  const [state, setState] = useState<State>({ kind: "loading" })
  const [categories, setCategories] = useState<Target[]>([])
  const [products, setProducts] = useState<Target[]>([])
  const [editing, setEditing] = useState<Ad | { kind: AdKind } | null>(null)
  const [removing, setRemoving] = useState<Ad | null>(null)

  const load = useCallback(
    () =>
      listAds(shopId)
        .then((ads) => setState({ kind: "ready", ads, readAt: Date.now() }))
        .catch(() => setState({ kind: "error" })),
    [shopId],
  )

  useEffect(() => {
    void load()
    // Sans ces listes, la publicité peut toujours mener à tous les produits ou aux promotions.
    listCategories(shopId)
      .then((list) => setCategories(list.map((c) => ({ id: c.id!, name: c.name! }))))
      .catch(() => {})
    listTargetProducts(shopId)
      .then(setProducts)
      .catch(() => {})
  }, [shopId, load])

  async function run(action: () => Promise<unknown>, success?: string) {
    try {
      await action()
      if (success) toast.success(success)
    } catch (e) {
      const code = problemCode(e)
      toast.error(t(code === "ad.conflict" || code === "ad.not-found" ? "errors.conflict" : "errors.generic"))
    }
    await load()
  }

  if (state.kind === "loading") return <p className="text-muted-foreground">{t("loading")}</p>
  if (state.kind === "error") {
    return (
      <p role="alert" className="text-danger">
        {t("errors.generic")}
      </p>
    )
  }
  const all = state.ads.ads ?? []

  function section(kind: AdKind, key: "slides" | "tiles") {
    const list = all.filter((ad) => ad.kind === kind)
    const move = (index: number, step: -1 | 1) => {
      const ids = list.map((ad) => ad.id!)
      ;[ids[index], ids[index + step]] = [ids[index + step]!, ids[index]!]
      return run(() => reorderAds(shopId, kind, ids))
    }
    const toggle = (ad: Ad) => run(() => updateAd(shopId, ad.id!, ad.version ?? 0, { ...ad, active: !ad.active }))
    return (
      <Card>
        <CardHeader>
          <CardTitle>{t(`${key}.title`)}</CardTitle>
          <CardDescription>{t(`${key}.description`)}</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col gap-3">
          {list.length === 0 ? (
            <p className="text-sm text-muted-foreground">{t(`${key}.empty`)}</p>
          ) : (
            <ul>
              {list.map((ad, i) => (
                <li key={ad.id} className="flex flex-wrap items-center gap-3 border-b border-border/60 py-3">
                  <img src={ad.imageUrl} alt="" className="aspect-video w-24 rounded-lg bg-muted object-cover" />
                  <div className="flex min-w-0 flex-1 flex-col gap-1">
                    <span className="truncate text-sm font-medium">{ad.title}</span>
                    <span className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                      <Badge variant={!ad.active ? "neutral" : ad.expired ? "warning" : "success"}>
                        {t(`status.${!ad.active ? "hidden" : ad.expired ? "ended" : "shown"}`)}
                      </Badge>
                      {ad.endsOn && <span>{t("until", { date: ad.endsOn.split("-").reverse().join("/") })}</span>}
                    </span>
                  </div>
                  <div className="flex flex-wrap items-center">
                    <Button
                      variant="ghost"
                      size="sm"
                      aria-label={t("up", { title: ad.title })}
                      disabled={i === 0}
                      onClick={() => void move(i, -1)}
                    >
                      <span aria-hidden>↑</span>
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      aria-label={t("down", { title: ad.title })}
                      disabled={i === list.length - 1}
                      onClick={() => void move(i, 1)}
                    >
                      <span aria-hidden>↓</span>
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      aria-label={t(ad.active ? "hide" : "show", { title: ad.title })}
                      onClick={() => void toggle(ad)}
                    >
                      {t(ad.active ? "hideShort" : "showShort")}
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      aria-label={t("edit", { title: ad.title })}
                      onClick={() => setEditing(ad)}
                    >
                      {t("editShort")}
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      aria-label={t("delete", { title: ad.title })}
                      onClick={() => setRemoving(ad)}
                    >
                      {t("deleteShort")}
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
          <p className="text-xs text-muted-foreground">{t(`${key}.limit`)}</p>
          <Button
            variant="outline"
            className="self-start"
            disabled={list.length >= LIMITS[kind]}
            onClick={() => setEditing({ kind })}
          >
            {t(`${key}.add`)}
          </Button>
        </CardContent>
      </Card>
    )
  }

  // Une date passée n'est pas renvoyée : l'API la refuserait.
  const flashEnd = state.ads.flashSaleEndsAt
  const running = flashEnd && Date.parse(flashEnd) > state.readAt ? flashEnd : undefined
  const ticker = state.ads.ticker ?? []

  return (
    <div className="flex flex-col gap-5">
      {section("SLIDE", "slides")}
      {section("TILE", "tiles")}
      <TickerCard
        ticker={ticker}
        onSave={(next) => run(() => saveAdSettings(shopId, next, running), t("settingsSaved"))}
      />
      <FlashCard key={running ?? ""} end={running} onSave={(end) => saveAdSettings(shopId, ticker, end).then(load)} />

      {editing && (
        <AdDialog
          shopId={shopId}
          ad={editing}
          categories={categories}
          products={products}
          onClose={() => setEditing(null)}
          onChanged={(conflict) => {
            setEditing(null)
            if (conflict) toast.error(t("errors.conflict"))
            else toast.success(t("saved"))
            void load()
          }}
        />
      )}

      <Dialog open={removing !== null} onOpenChange={(open) => !open && setRemoving(null)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t("confirm.title")}</DialogTitle>
            <DialogDescription>{t("confirm.description")}</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild>
              <Button variant="outline">{t("confirm.cancel")}</Button>
            </DialogClose>
            <Button
              variant="destructive"
              onClick={() => {
                const id = removing!.id!
                setRemoving(null)
                void run(() => deleteAd(shopId, id), t("deleted"))
              }}
            >
              {t("confirm.delete")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}

function TickerCard({ ticker, onSave }: { ticker: string[]; onSave: (ticker: string[]) => Promise<void> }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.ads.ticker" })
  const { t: tAds } = useTranslation(undefined, { keyPrefix: "backoffice.ads" })
  const [message, setMessage] = useState("")
  const full = ticker.length >= TICKER_MAX

  function add(e: FormEvent) {
    e.preventDefault()
    if (!message.trim() || full) return
    void onSave([...ticker, message.trim()]).then(() => setMessage(""))
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        <ul className="flex flex-col gap-2">
          {ticker.map((text, i) => (
            <li key={i} className="flex items-center gap-2 rounded-lg bg-muted/60 py-1 pr-1 pl-3 text-sm">
              <span className="min-w-0 flex-1 break-words">{text}</span>
              <Button
                variant="ghost"
                size="sm"
                aria-label={t("remove", { message: text })}
                onClick={() => void onSave(ticker.filter((_, j) => j !== i))}
              >
                {tAds("removeShort")}
              </Button>
            </li>
          ))}
        </ul>
        <form onSubmit={add} className="flex items-end gap-2">
          <Field>
            <FieldLabel htmlFor="ad-message">{t("label")}</FieldLabel>
            <Input
              id="ad-message"
              value={message}
              maxLength={MESSAGE_MAX}
              placeholder={t("placeholder")}
              disabled={full}
              onChange={(e) => setMessage(e.target.value)}
            />
          </Field>
          <Button type="submit" variant="outline" disabled={!message.trim() || full}>
            {t("add")}
          </Button>
        </form>
      </CardContent>
    </Card>
  )
}

function FlashCard({ end, onSave }: { end?: string; onSave: (end?: string) => Promise<unknown> }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.ads.flash" })
  const { t: tAds } = useTranslation(undefined, { keyPrefix: "backoffice.ads" })
  const [value, setValue] = useState(() => fromIso(end))
  const [error, setError] = useState<string | null>(null)

  async function save(next?: string) {
    setError(null)
    try {
      await onSave(next)
      toast.success(tAds("settingsSaved"))
    } catch (e) {
      setError(problemCode(e) === "ad.invalid" ? t("invalid") : tAds("errors.generic"))
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent>
        <form
          noValidate
          className="flex flex-col gap-3"
          onSubmit={(e) => {
            e.preventDefault()
            const next = toIso(value)
            if (next) void save(next)
            else setError(t("invalid"))
          }}
        >
          <Field>
            <FieldLabel htmlFor="ad-flash">{t("end")}</FieldLabel>
            <Input id="ad-flash" type="datetime-local" value={value} onChange={(e) => setValue(e.target.value)} />
            {error && (
              <FieldDescription role="alert" className="text-danger">
                {error}
              </FieldDescription>
            )}
          </Field>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" variant="outline">
              {t("save")}
            </Button>
            {end && (
              <Button type="button" variant="ghost" onClick={() => void save(undefined)}>
                {t("stop")}
              </Button>
            )}
          </div>
        </form>
      </CardContent>
    </Card>
  )
}
