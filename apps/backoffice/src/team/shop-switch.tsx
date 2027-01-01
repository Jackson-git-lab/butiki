import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { reloadAt } from "./reload"
import { myShops, switchShop, type MyShop } from "./team-api"

/** Choix de la boutique, à partir de deux. */
export function ShopSwitch({ current }: { current?: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.team.switch" })
  const [shops, setShops] = useState<MyShop[]>([])
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    let active = true
    myShops()
      .then((list) => active && setShops(list))
      .catch(() => {})
    return () => {
      active = false
    }
  }, [])

  if (shops.length < 2) return null

  async function choose(shopId: string) {
    setFailed(false)
    try {
      await switchShop(shopId)
      reloadAt("/")
    } catch {
      setFailed(true)
    }
  }

  return (
    <span className="inline-flex items-center gap-2">
      <select
        aria-label={t("label")}
        className="min-h-11 max-w-44 rounded-lg border border-border bg-card px-2 text-sm"
        value={current ?? ""}
        onChange={(e) => void choose(e.target.value)}
      >
        {shops.map((shop, index) => (
          <option key={shop.shopId} value={shop.shopId}>
            {shop.shopName ?? t(shop.role === "SHOP_OWNER" ? "mine" : "unnamed", { number: index + 1 })}
          </option>
        ))}
      </select>
      {failed && (
        <span role="alert" className="text-sm text-danger">
          {t("failed")}
        </span>
      )}
    </span>
  )
}
