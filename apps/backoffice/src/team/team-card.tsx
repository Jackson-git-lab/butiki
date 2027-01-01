import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogTitle } from "@butiki/ui/components/ui/dialog"
import { useCallback, useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { ReauthDialog } from "../auth/reauth-dialog"
import { getSubscription, type Subscription } from "../subscription/subscription-api"
import { InvitationLink } from "./invitation-link"
import { InviteDialog } from "./invite-dialog"
import {
  cancelInvitation,
  changeProfile,
  codeOf,
  getTeam,
  PROFILES,
  removeMember,
  resendInvitation,
  teamError,
  type InvitationSent,
  type Profile,
  type Team,
  type TeamError,
  type TeamMember,
} from "./team-api"

type Offer = Pick<Subscription, "teamIncluded" | "quotas">

/**
 * Employés et invitations. La fonction appartient à des offres qui ne sont pas encore proposées : sans elle et sans
 * personne dans l'équipe, la carte n'apparaît pas. Une équipe qui a perdu son offre reste visible, pour retirer.
 */
export function TeamCard({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.team" })
  const [team, setTeam] = useState<Team>()
  const [offer, setOffer] = useState<Offer>()
  const [inviting, setInviting] = useState(false)
  const [removing, setRemoving] = useState<TeamMember>()
  const [sent, setSent] = useState<{ value: InvitationSent; byEmail: boolean }>()
  const [failure, setFailure] = useState<TeamError | null>(null)
  const [notice, setNotice] = useState<"removedNow" | "removedSoon" | "changedNow" | "changedSoon" | null>(null)
  // L'action refusée faute d'authentification récente, rejouée après le code.
  const [reauth, setReauth] = useState<{ retry?: () => void }>()
  const [busy, setBusy] = useState(false)

  const load = useCallback(
    () =>
      Promise.all([getTeam(shopId), getSubscription(shopId)]).then(([members, subscription]) => {
        setTeam(members)
        setOffer(subscription)
      }),
    [shopId],
  )

  useEffect(() => {
    // Un échec laisse la carte absente : le reste des paramètres doit rester utilisable.
    load().catch(() => {})
  }, [load])

  if (!team || !offer) return null
  const used = team.members.length + team.invitations.length
  if (!offer.teamIncluded && used === 0) return null
  const max = offer.quotas.maxStaff

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setFailure(null)
    setNotice(null)
    try {
      await action()
      await load()
    } catch (e) {
      if (codeOf(e) === "auth.reauthentication-required") setReauth({ retry: () => void run(action) })
      else setFailure(teamError(e))
    } finally {
      setBusy(false)
    }
  }

  const remove = (member: TeamMember) => {
    setRemoving(undefined)
    void run(async () => {
      const { immediate } = await removeMember(shopId, member.accountId)
      setNotice(immediate ? "removedNow" : "removedSoon")
    })
  }

  const change = (member: TeamMember, profile: Profile) =>
    void run(async () => {
      const { immediate } = await changeProfile(shopId, member.accountId, profile)
      setNotice(immediate ? "changedNow" : "changedSoon")
    })

  const nameOf = (member: TeamMember) => member.displayName ?? t("unnamed")

  return (
    <Card id="equipe">
      <CardHeader>
        <CardTitle>
          <h2>{t("title")}</h2>
        </CardTitle>
        <CardDescription>
          {offer.teamIncluded ? (max == null ? t("description") : t("places", { used, max })) : t("notInPlan")}
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <ul className="flex flex-col divide-y divide-border/60">
          {team.members.map((member) => (
            <li key={member.accountId} className="flex flex-wrap items-center justify-between gap-2 py-3">
              <span className="font-medium">{nameOf(member)}</span>
              <span className="flex flex-wrap items-center gap-2">
                <select
                  aria-label={t("profileOf", { name: nameOf(member) })}
                  className="min-h-11 rounded-lg border border-border bg-card px-3 text-sm"
                  disabled={busy}
                  value={member.profile ?? ""}
                  onChange={(e) => change(member, e.target.value as Profile)}
                >
                  {!member.profile && <option value="">{t("noProfile")}</option>}
                  {PROFILES.map((value) => (
                    <option key={value} value={value}>
                      {t(`profiles.${value}`)}
                    </option>
                  ))}
                </select>
                <Button variant="outline" className="min-h-11" disabled={busy} onClick={() => setRemoving(member)}>
                  {t("remove")}
                </Button>
              </span>
            </li>
          ))}
          {team.invitations.map((invitation) => (
            <li key={invitation.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
              <span className="flex flex-col">
                <span className="font-medium">{invitation.displayName}</span>
                <span className="text-sm text-muted-foreground">
                  {invitation.contact} · {t(`profiles.${invitation.profile}`)}
                </span>
                <span className="text-sm text-muted-foreground">
                  {t("pending", {
                    date: new Intl.DateTimeFormat(i18n.language, { dateStyle: "medium" }).format(
                      new Date(invitation.expiresAt),
                    ),
                  })}
                </span>
              </span>
              <span className="flex flex-wrap items-center gap-2">
                {offer.teamIncluded && invitation.resendsLeft > 0 && (
                  <Button
                    variant="outline"
                    className="min-h-11"
                    disabled={busy}
                    onClick={() =>
                      void run(async () =>
                        setSent({
                          value: await resendInvitation(shopId, invitation.id),
                          byEmail: invitation.contact.includes("@"),
                        }),
                      )
                    }
                  >
                    {t("resend")}
                  </Button>
                )}
                <Button
                  variant="outline"
                  className="min-h-11"
                  disabled={busy}
                  onClick={() => void run(async () => void (await cancelInvitation(shopId, invitation.id)))}
                >
                  {t("cancelInvitation")}
                </Button>
              </span>
            </li>
          ))}
        </ul>
        {used === 0 && <p className="text-sm text-muted-foreground">{t("empty")}</p>}
        {notice && (
          <p role="status" className="text-sm">
            {t(notice)}
          </p>
        )}
        {failure && (
          <p role="alert" className="text-sm text-danger">
            {t(`errors.${failure}`)}
          </p>
        )}
        {offer.teamIncluded && (
          <Button
            className="min-h-11 self-start"
            disabled={max != null && used >= max}
            onClick={() => setInviting(true)}
          >
            {t("invite.open")}
          </Button>
        )}
      </CardContent>

      {inviting && (
        <InviteDialog
          shopId={shopId}
          hidden={!!reauth}
          onSent={() => void load().catch(() => {})}
          onReauth={() => setReauth({})}
          onClose={() => setInviting(false)}
        />
      )}
      {reauth && (
        <ReauthDialog
          onVerified={() => {
            const retry = reauth.retry
            setReauth(undefined)
            retry?.()
          }}
          onCancel={() => setReauth(undefined)}
        />
      )}
      <Dialog open={!!removing} onOpenChange={(open) => !open && setRemoving(undefined)}>
        <DialogContent className="sm:max-w-md">
          <DialogTitle>{t("removeTitle", { name: removing ? nameOf(removing) : "" })}</DialogTitle>
          <DialogDescription>{t("removeDescription")}</DialogDescription>
          <DialogFooter>
            <Button variant="outline" className="min-h-11" onClick={() => setRemoving(undefined)}>
              {t("cancel")}
            </Button>
            <Button variant="destructive" className="min-h-11" onClick={() => removing && remove(removing)}>
              {t("removeConfirm")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
      <Dialog open={!!sent} onOpenChange={(open) => !open && setSent(undefined)}>
        <DialogContent className="sm:max-w-md">
          <DialogTitle>{t("resentTitle")}</DialogTitle>
          <DialogDescription>{t("resentDescription")}</DialogDescription>
          {sent && <InvitationLink sent={sent.value} byEmail={sent.byEmail} />}
          <DialogFooter>
            <Button className="min-h-11" onClick={() => setSent(undefined)}>
              {t("invite.done")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </Card>
  )
}
