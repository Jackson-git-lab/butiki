import { Button } from "@butiki/ui/components/ui/button"
import { useTranslation } from "react-i18next"
import { Outlet } from "react-router"
import { AuthScreen, Failure, SignOutButton } from "./auth-screen"
import { MfaSetup } from "./mfa-setup"
import { AdminRole } from "./role"
import { SecondFactorForm } from "./second-factor-form"
import { useReloadSession, useSession } from "./session"
import { SignIn } from "./sign-in"
import { StepUpProvider } from "./step-up"

/**
 * Rien de la console n'est monté tant que la session n'est pas complète ; l'adresse demandée est gardée. Ce n'est
 * qu'un confort : les droits sont vérifiés par la passerelle et les services.
 */
export function SessionGate() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.auth" })
  const { t: tCommon } = useTranslation()
  const session = useSession()
  const reload = useReloadSession()

  if (!session.data) {
    return (
      <AuthScreen title={t("title")}>
        {session.isError ? (
          <>
            <Failure error={session.error} />
            <Button className="min-h-11" onClick={() => void session.refetch()}>
              {t("retry")}
            </Button>
          </>
        ) : (
          <p role="status">{t("loading")}</p>
        )}
      </AuthScreen>
    )
  }

  switch (session.data.status) {
    case "signed-out":
      return <SignIn />
    case "code":
      return (
        <AuthScreen title={tCommon("common.secondFactor.title")}>
          <SecondFactorForm onVerified={reload} />
          <SignOutButton />
        </AuthScreen>
      )
    case "setup":
      return <MfaSetup />
    case "denied":
      return (
        <AuthScreen title={t("denied.title")}>
          <p className="text-sm">{t("denied.description")}</p>
          <SignOutButton />
        </AuthScreen>
      )
    case "ready":
      return (
        <AdminRole value={session.data.admin ?? false}>
          <StepUpProvider>
            <Outlet />
          </StepUpProvider>
        </AdminRole>
      )
  }
}
