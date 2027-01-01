import { Button } from "@butiki/ui/components/ui/button"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useLocation } from "react-router"
import { SHOP_WIZARD } from "./sign-up"
import { ClosedCard } from "../settings/closed-card"
import { ClosureCard } from "../settings/closure-card"
import { ExportCard } from "../settings/export-card"
import { LegalCard } from "../settings/legal-card"
import { PublicationCard } from "../settings/publication-card"
import { VerificationCard } from "../settings/verification-card"
import { currentShop, legalInfo, type SellerLegalInfo, type Shop } from "../settings/settings-api"
import { TeamCard } from "../team/team-card"

type State =
  | { kind: "loading" }
  | { kind: "error" }
  | { kind: "no-shop" }
  | { kind: "ready"; shop: Shop; legal: SellerLegalInfo | null }

/** Paramètres de la boutique : publication, informations légales, vérification du vendeur, équipe, export comptable et fermeture (`/parametres#informations-legales`). */
export function SettingsPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.settings" })
  const { hash } = useLocation()
  const [state, setState] = useState<State>({ kind: "loading" })

  useEffect(() => {
    let active = true
    currentShop()
      .then(async (shop) => {
        if (!active) return
        if (!shop) return setState({ kind: "no-shop" })
        const legal = await legalInfo(shop.id!)
        if (active) setState({ kind: "ready", shop, legal })
      })
      .catch(() => {
        if (active) setState({ kind: "error" })
      })
    return () => {
      active = false
    }
  }, [])

  // Lien direct vers une section (depuis « Publier », par exemple).
  useEffect(() => {
    if (state.kind === "ready" && hash) document.getElementById(hash.slice(1))?.scrollIntoView?.({ block: "start" })
  }, [state.kind, hash])

  const update = (shop: Shop) => setState((s) => (s.kind === "ready" ? { ...s, shop } : s))

  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {state.kind === "loading" && <p className="text-muted-foreground">{t("loading")}</p>}
      {state.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("errors.generic")}
        </p>
      )}
      {state.kind === "no-shop" && (
        <div className="flex flex-col items-start gap-3">
          <p>{t("noShop")}</p>
          <Button asChild>
            <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
          </Button>
        </div>
      )}
      {state.kind === "ready" && state.shop.status === "CLOSED" && <ClosedCard shopId={state.shop.id!} />}
      {state.kind === "ready" && state.shop.status !== "CLOSED" && (
        <>
          <PublicationCard shop={state.shop} onChange={update} />
          <LegalCard shop={state.shop} initial={state.legal} onSaved={update} />
          <VerificationCard shop={state.shop} />
          <TeamCard shopId={state.shop.id!} />
          <ExportCard shopId={state.shop.id!} />
          <ClosureCard shop={state.shop} onClosed={() => update({ ...state.shop, status: "CLOSED" })} />
        </>
      )}
    </div>
  )
}
