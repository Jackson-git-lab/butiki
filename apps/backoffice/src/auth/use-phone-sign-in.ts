import { useEffect, useState } from "react"
import { api } from "../api"

/**
 * La connexion par téléphone est fermée tant qu'aucun fournisseur SMS n'est branché. `undefined` le temps de la
 * réponse ; sans réponse, on la propose : l'API refuse de toute façon.
 */
export function usePhoneSignIn() {
  const [open, setOpen] = useState<boolean>()

  useEffect(() => {
    let active = true
    api.identity
      .GET("/auth/methods")
      .then(({ data }) => active && setOpen(data?.phone !== false))
      .catch(() => active && setOpen(true))
    return () => {
      active = false
    }
  }, [])

  return open
}
