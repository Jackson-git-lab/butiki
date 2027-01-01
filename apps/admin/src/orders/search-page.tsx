import { Button } from "@butiki/ui/components/ui/button"
import { useMutation } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { listShops } from "../shops/shops-api"
import { OrdersError, searchOrders } from "./orders-api"
import { OrderResults, OrdersFailure } from "./orders-view"

const CONTROL =
  "min-h-11 min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

type Criteria = { phone: string } | { slug: string; number: string }

/** La boutique se désigne par son adresse : l'API de recherche attend son identifiant. */
async function find(criteria: Criteria) {
  if ("phone" in criteria) return searchOrders({ phone: criteria.phone })
  const { items } = await listShops({ q: criteria.slug, limit: 100, offset: 0 })
  const shop = items.find((s) => s.slug === criteria.slug)
  if (!shop) throw new OrdersError(404)
  return searchOrders({ shopId: shop.id, number: criteria.number })
}

/** Retrouver une commande : par le téléphone complet du client, ou par la boutique et le numéro. */
export function SearchPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.search" })
  const [phone, setPhone] = useState("")
  const [slug, setSlug] = useState("")
  const [number, setNumber] = useState("")
  // Une recherche par envoi du formulaire : chacune est journalisée.
  const search = useMutation({ mutationFn: find })

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <p className="text-sm text-muted-foreground">{t("notice")}</p>
      <form
        className="flex min-w-0 flex-wrap items-end gap-4"
        onSubmit={(e) => {
          e.preventDefault()
          search.mutate({ phone: phone.trim() })
        }}
      >
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("phone")}
          <input
            type="tel"
            autoComplete="off"
            className={CONTROL}
            value={phone}
            maxLength={24}
            onChange={(e) => setPhone(e.target.value)}
          />
        </label>
        <Button type="submit" variant="outline" className="min-h-11" disabled={!phone.trim() || search.isPending}>
          {t("byPhone")}
        </Button>
      </form>
      <form
        className="flex min-w-0 flex-wrap items-end gap-4"
        onSubmit={(e) => {
          e.preventDefault()
          search.mutate({ slug: slug.trim().toLowerCase(), number: number.trim() })
        }}
      >
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("shopAddress")}
          <input
            type="text"
            autoComplete="off"
            className={CONTROL}
            value={slug}
            maxLength={60}
            onChange={(e) => setSlug(e.target.value)}
          />
        </label>
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("number")}
          <input
            type="text"
            inputMode="numeric"
            autoComplete="off"
            className={CONTROL}
            value={number}
            maxLength={12}
            onChange={(e) => setNumber(e.target.value)}
          />
        </label>
        <Button
          type="submit"
          variant="outline"
          className="min-h-11"
          disabled={!slug.trim() || !number.trim() || search.isPending}
        >
          {t("byNumber")}
        </Button>
      </form>
      {search.isPending && <p role="status">{t("loading")}</p>}
      {search.isError && <OrdersFailure error={search.error} />}
      {search.isSuccess && <OrderResults items={search.data} />}
    </div>
  )
}
