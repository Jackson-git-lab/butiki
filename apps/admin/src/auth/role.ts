import { createContext, useContext } from "react"

/**
 * Le support consulte, l'administrateur modifie. Ce n'est qu'un confort d'affichage : les services refusent toute
 * écriture au support.
 */
export const AdminRole = createContext(false)

export const useIsAdmin = () => useContext(AdminRole)
