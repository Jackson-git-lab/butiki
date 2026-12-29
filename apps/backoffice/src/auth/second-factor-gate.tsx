import { SecondFactorForm } from "@butiki/ui/components/second-factor-form"
import { Button } from "@butiki/ui/components/ui/button"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Outlet, useNavigate } from "react-router"
import { api } from "../api"
import { currentAccount } from "../onboarding/shop-api"
import { AuthError, signOut, verifySecondFactor } from "./auth-api"
import { AuthLayout } from "./auth-layout"
import { failureMessage } from "./messages"

const SIGN_IN = "/connexion"
const SESSION_LOST = ["session.missing", "session.invalid", "session.reused"]

const problemCode = (error: unknown) =>
  error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : undefined

/**
 * Validation en deux étapes (SMS, e-mail ou Google) : tant que le code n'est pas saisi, la session est restreinte et
 * aucune page du back-office n'est montée. L'adresse demandée est gardée. Sans réponse ou sans session, les pages
 * s'affichent : les droits sont vérifiés par la passerelle et les services.
 */
export function SecondFactorGate() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [codeRequired, setCodeRequired] = useState<boolean>()
  const [leaving, setLeaving] = useState(false)
  const [leaveFailed, setLeaveFailed] = useState(false)

  useEffect(() => {
    let active = true
    currentAccount()
      .then((me) => active && setCodeRequired(!!me?.mfaRequired))
      .catch(() => active && setCodeRequired(false))
    return () => {
      active = false
    }
  }, [])

  // Rien tant que la session n'est pas connue : les pages ne doivent pas appeler l'API avec une session restreinte.
  if (codeRequired === undefined) return null
  if (!codeRequired) return <Outlet />

  async function leave() {
    setLeaving(true)
    setLeaveFailed(false)
    try {
      await signOut()
      void navigate(SIGN_IN)
    } catch {
      setLeaveFailed(true)
      setLeaving(false)
    }
  }

  return (
    <AuthLayout title={t("common.secondFactor.title")}>
      <div className="flex flex-col gap-3">
        <SecondFactorForm
          labels={{
            code: t("common.secondFactor.codeLabel"),
            recovery: t("common.secondFactor.recoveryLabel"),
            submit: t("common.secondFactor.submit"),
            useRecovery: t("common.secondFactor.useRecovery"),
            useApp: t("common.secondFactor.useApp"),
          }}
          onSubmit={(proof) =>
            verifySecondFactor(proof).catch(async (error: unknown) => {
              // Désactivée depuis un autre appareil : plus de code à saisir, le renouvellement rend les droits.
              if (problemCode(error) === "mfa.not-enabled") return api.identity.POST("/auth/refresh")
              if (SESSION_LOST.includes(problemCode(error) ?? "")) void navigate(SIGN_IN)
              throw error
            })
          }
          onVerified={() => setCodeRequired(false)}
          errorMessage={(error) =>
            error instanceof AuthError ? failureMessage(error.failure, t) : t("backoffice.auth.errors.unavailable")
          }
          isLocked={(error) => problemCode(error) === "mfa.locked"}
        />
        <Button variant="outline" className="min-h-11" disabled={leaving} onClick={() => void leave()}>
          {t("common.secondFactor.signOut")}
        </Button>
        {leaveFailed && (
          <p role="alert" className="text-sm text-danger">
            {t("common.secondFactor.signOutFailed")}
          </p>
        )}
      </div>
    </AuthLayout>
  )
}
