import { createContext, useCallback, useContext } from "react"

/** Demande le code ; vrai s'il a été accepté, faux si la personne renonce. */
export type Ask = () => Promise<boolean>

export const StepUpContext = createContext<Ask>(async () => false)

const needsStepUp = (error: unknown) => (error as { code?: unknown } | null)?.code === "auth.reauthentication-required"

/**
 * Enveloppe une action sensible : si l'API exige une authentification récente, demande le code puis rejoue l'action,
 * une seule fois. Si la personne renonce, rien n'est renvoyé et le refus d'origine reste affiché.
 */
export function useStepUp() {
  const ask = useContext(StepUpContext)
  return useCallback(
    async <T>(action: () => Promise<T>): Promise<T> => {
      try {
        return await action()
      } catch (error) {
        if (!needsStepUp(error) || !(await ask())) throw error
        return action()
      }
    },
    [ask],
  )
}
