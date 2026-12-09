import { useTranslation } from "react-i18next"
import { Link, useNavigate, useSearchParams } from "react-router"
import { AuthChoice } from "../auth/auth-choice"
import { AuthLayout, Consent } from "../auth/auth-layout"
import { googleErrorMessage } from "../auth/messages"
import { HOME, useSignedInRedirect } from "../auth/use-signed-in-redirect"

export function SignInPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const googleError = params.get("auth_error")

  useSignedInRedirect(!!googleError)

  return (
    <AuthLayout
      title={t("backoffice.auth.signIn.title")}
      desc={t("backoffice.auth.signIn.description")}
      foot={
        <>
          {t("backoffice.auth.signIn.noShop")}{" "}
          <Link to="/bienvenue" className="font-medium text-primary-ink underline-offset-2 hover:underline">
            {t("backoffice.auth.signIn.createShop")}
          </Link>
        </>
      }
    >
      <AuthChoice
        mode="signIn"
        returnPath="/connexion"
        initialError={googleError && googleErrorMessage(googleError, t)}
        onSignedIn={() => void navigate(HOME, { replace: true })}
      />
      <Consent />
    </AuthLayout>
  )
}
