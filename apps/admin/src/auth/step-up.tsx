import { Button } from "@butiki/ui/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogTitle } from "@butiki/ui/components/ui/dialog"
import { useCallback, useEffect, useRef, useState, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { SecondFactorForm } from "./second-factor-form"
import { StepUpContext, type Ask } from "./use-step-up"

type Waiting = { promise: Promise<boolean>; resolve: (verified: boolean) => void }

export function StepUpProvider({ children }: { children: ReactNode }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.auth.stepUp" })
  const waiting = useRef<Waiting | null>(null)
  const [current, setCurrent] = useState<Waiting | null>(null)

  // Ne vaut que pour la demande en cours : la réponse tardive d'une demande annulée ne fait rien.
  const settle = useCallback((request: Waiting | null, verified: boolean) => {
    if (!request || waiting.current !== request) return
    waiting.current = null
    setCurrent(null)
    request.resolve(verified)
  }, [])

  // Plusieurs actions refusées en même temps partagent la même saisie.
  const ask = useCallback<Ask>(() => {
    if (!waiting.current) {
      let resolve!: Waiting["resolve"]
      const promise = new Promise<boolean>((done) => (resolve = done))
      waiting.current = { promise, resolve }
      setCurrent(waiting.current)
    }
    return waiting.current.promise
  }, [])

  useEffect(() => () => settle(waiting.current, false), [settle])

  return (
    <StepUpContext.Provider value={ask}>
      {children}
      <Dialog open={current !== null} onOpenChange={(open) => !open && settle(current, false)}>
        <DialogContent showCloseButton={false}>
          <DialogTitle>{t("title")}</DialogTitle>
          <DialogDescription>{t("description")}</DialogDescription>
          <SecondFactorForm onVerified={() => settle(current, true)} />
          <Button type="button" variant="outline" className="min-h-11" onClick={() => settle(current, false)}>
            {t("cancel")}
          </Button>
        </DialogContent>
      </Dialog>
    </StepUpContext.Provider>
  )
}
