import { useEffect } from "react"
import { useNavigate } from "react-router"
import { isSignedIn } from "./auth-api"

/** Page d'arrivée une fois connecté. */
export const HOME = "/"

/**
 * Envoie vers l'accueil (ou `to`) si une session est déjà ouverte : retour de Google réussi, ou onglet déjà connecté.
 * Rien à vérifier quand Google revient avec une erreur.
 */
export function useSignedInRedirect(skip: boolean, to: string = HOME) {
  const navigate = useNavigate()
  useEffect(() => {
    if (skip) return
    let active = true
    void isSignedIn().then((signedIn) => {
      if (active && signedIn) void navigate(to, { replace: true })
    })
    return () => {
      active = false
    }
  }, [skip, to, navigate])
}
