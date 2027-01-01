import { Button } from "@butiki/ui/components/ui/button"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useLocation, useNavigate } from "react-router"
import { AuthChoice } from "../auth/auth-choice"
import { AuthLayout, Consent } from "../auth/auth-layout"
import { signOut } from "../auth/auth-api"
import { currentAccount } from "../onboarding/shop-api"
import { reloadAt } from "../team/reload"
import {
  acceptInvitation,
  codeOf,
  previewInvitation,
  switchShop,
  teamError,
  type InvitationPreview,
  type TeamError,
} from "../team/team-api"

const STORE = "butiki.invitation"

type State =
  | { kind: "loading" }
  | { kind: "failed"; error: TeamError | "missing" }
  | { kind: "ready"; preview: InvitationPreview; signedIn: boolean }

/**
 * Lien d'invitation : /invitation#jeton. Le jeton est lu puis retiré de l'adresse, et gardé le temps de la connexion
 * (Google recharge la page).
 */
export function InvitationPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { hash } = useLocation()
  const [token] = useState(() => {
    const fromLink = hash.slice(1)
    if (fromLink) sessionStorage.setItem(STORE, fromLink)
    return fromLink || sessionStorage.getItem(STORE) || ""
  })
  const [state, setState] = useState<State>(token ? { kind: "loading" } : { kind: "failed", error: "missing" })
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<TeamError | null>(null)

  useEffect(() => {
    if (hash) void navigate("/invitation", { replace: true })
  }, [hash, navigate])

  useEffect(() => {
    if (!token) return
    let active = true
    void (async () => {
      try {
        const [preview, account] = await Promise.all([previewInvitation(token), currentAccount().catch(() => null)])
        if (active) setState({ kind: "ready", preview, signedIn: !!account })
      } catch (e) {
        if (active) setState({ kind: "failed", error: teamError(e) })
      }
    })()
    return () => {
      active = false
    }
  }, [token])

  async function accept() {
    setBusy(true)
    setFailure(null)
    try {
      const { shopId } = await acceptInvitation(token)
      sessionStorage.removeItem(STORE)
      await switchShop(shopId)
      reloadAt("/")
    } catch (e) {
      // Second facteur pas encore saisi : la page se recharge et le demande.
      if (codeOf(e) === "mfa.required") return reloadAt("/invitation")
      setFailure(teamError(e))
      setBusy(false)
    }
  }

  async function changeAccount() {
    await signOut().catch(() => {})
    reloadAt("/invitation")
  }

  const preview = state.kind === "ready" ? state.preview : undefined

  return (
    <AuthLayout title={t("backoffice.invitation.title")}>
      <div className="flex flex-col gap-3">
        {state.kind === "loading" && <p className="text-muted-foreground">{t("backoffice.invitation.loading")}</p>}
        {state.kind === "failed" && (
          <p role="alert">
            {state.error === "missing"
              ? t("backoffice.invitation.missing")
              : t(`backoffice.team.errors.${state.error}`)}
          </p>
        )}
        {preview && (
          <>
            <p>
              {t("backoffice.invitation.summary", {
                shop: preview.shopName,
                profile: t(`backoffice.team.profiles.${preview.profile}`),
              })}
            </p>
            <p className="text-sm text-muted-foreground">
              {t("backoffice.invitation.contact", { contact: preview.contact })}
            </p>
          </>
        )}
        {state.kind === "ready" && state.signedIn && (
          <>
            <Button size="xl" className="w-full" disabled={busy} onClick={() => void accept()}>
              {t(busy ? "backoffice.invitation.accepting" : "backoffice.invitation.accept")}
            </Button>
            <Button variant="outline" className="min-h-11" disabled={busy} onClick={() => void changeAccount()}>
              {t("backoffice.invitation.otherAccount")}
            </Button>
          </>
        )}
        {state.kind === "ready" && !state.signedIn && (
          <>
            <AuthChoice mode="signIn" returnPath="/invitation" onSignedIn={() => reloadAt("/invitation")} />
            <Consent />
          </>
        )}
        {failure && (
          <p role="alert" className="text-sm text-danger">
            {t(`backoffice.team.errors.${failure}`)}
          </p>
        )}
        {state.kind === "failed" && (
          <Link to="/" className="inline-flex min-h-11 items-center self-center text-sm underline">
            {t("common.homeLink")}
          </Link>
        )}
      </div>
    </AuthLayout>
  )
}
