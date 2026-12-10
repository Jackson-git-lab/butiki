import { useEffect, useState } from "react"
import { currentShop, type Shop } from "../settings/settings-api"

export type ShopState = { kind: "loading" } | { kind: "error" } | { kind: "no-shop" } | { kind: "ready"; shop: Shop }

/** La boutique du compte connecté, chargée une fois. */
export function useCurrentShop(): ShopState {
  const [state, setState] = useState<ShopState>({ kind: "loading" })
  useEffect(() => {
    let active = true
    currentShop()
      .then((shop) => active && setState(shop ? { kind: "ready", shop } : { kind: "no-shop" }))
      .catch(() => active && setState({ kind: "error" }))
    return () => {
      active = false
    }
  }, [])
  return state
}
