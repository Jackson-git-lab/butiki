import { useTranslation } from "react-i18next"
import { Link, useNavigate, useSearchParams } from "react-router"
import { AuthChoice } from "../auth/auth-choice"
import { AuthLayout, Consent } from "../auth/auth-layout"
import { googleErrorMessage } from "../auth/messages"
import { useSignedInRedirect } from "../auth/use-signed-in-redirect"

export const TRIAL_DAYS = 14

/** Où continuer une fois le compte créé : les questions sur la boutique. */
export const SHOP_WIZARD = "/bienvenue/boutique"

/** Début de « Créez votre boutique » : la création du compte, puis l'assistant. */
export function SignUpPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const googleError = params.get("auth_error")

  useSignedInRedirect(!!googleError, SHOP_WIZARD)

  return (
    <AuthLayout
      title={t("backoffice.auth.signUp.title")}
      desc={t("backoffice.auth.signUp.description", { days: TRIAL_DAYS })}
      foot={
        <>
          {t("backoffice.auth.signUp.hasShop")}{" "}
          <Link to="/connexion" className="font-medium text-primary-ink underline-offset-2 hover:underline">
            {t("backoffice.auth.signUp.signIn")}
          </Link>
        </>
      }
    >
      <AuthChoice
        mode="signUp"
        returnPath="/bienvenue"
        initialError={googleError && googleErrorMessage(googleError, t)}
        onSignedIn={() => void navigate(SHOP_WIZARD, { replace: true })}
      />
      <Consent />
    </AuthLayout>
  )
}
