import { SecondFactorForm as CodeForm } from "@butiki/ui/components/second-factor-form"
import { useTranslation } from "react-i18next"
import { verifySecondFactor } from "./auth-api"
import { failureMessage, isProblem } from "./messages"
import { useReloadSession } from "./session"

export function SecondFactorForm({ onVerified }: { onVerified: () => unknown }) {
  const { t } = useTranslation()
  const reload = useReloadSession()

  return (
    <CodeForm
      labels={{
        code: t("common.secondFactor.codeLabel"),
        recovery: t("common.secondFactor.recoveryLabel"),
        submit: t("common.secondFactor.submit"),
        useRecovery: t("common.secondFactor.useRecovery"),
        useApp: t("common.secondFactor.useApp"),
      }}
      onSubmit={(proof) =>
        verifySecondFactor(proof).catch((error: unknown) => {
          // La session n'existe plus : relire son état ramène à la connexion.
          if (["session.missing", "session.invalid", "session.reused"].some((code) => isProblem(error, code))) {
            void reload()
          }
          throw error
        })
      }
      onVerified={onVerified}
      errorMessage={(error) => failureMessage(error, t)}
      isLocked={(error) => isProblem(error, "mfa.locked")}
    />
  )
}
