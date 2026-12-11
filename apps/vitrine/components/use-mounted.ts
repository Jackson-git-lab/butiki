import { useSyncExternalStore } from "react"

const noSubscription = () => () => {}

/** Faux au rendu serveur et à l'hydratation, vrai ensuite : le navigateur (stockage, jetons) peut être lu. */
export function useMounted() {
  return useSyncExternalStore(
    noSubscription,
    () => true,
    () => false,
  )
}
