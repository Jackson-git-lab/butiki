import { Button } from "@butiki/ui/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogTitle } from "@butiki/ui/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { InvitationLink } from "./invitation-link"
import { codeOf, invite, PROFILES, teamError, type InvitationSent, type Profile, type TeamError } from "./team-api"

/**
 * Inviter par e-mail ou par téléphone. `onReauth` : l'API demande une authentification récente ; la saisie est gardée
 * et la personne renvoie ensuite le formulaire.
 */
export function InviteDialog({
  shopId,
  hidden,
  onSent,
  onReauth,
  onClose,
}: {
  shopId: string
  hidden: boolean
  onSent: () => void
  onReauth: () => void
  onClose: () => void
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.team" })
  const [name, setName] = useState("")
  const [contact, setContact] = useState("")
  const [profile, setProfile] = useState<Profile>("SELLER")
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<TeamError | "nameRequired" | "contactRequired" | null>(null)
  const [sent, setSent] = useState<InvitationSent>()
  const byEmail = contact.includes("@")

  async function submit() {
    if (!name.trim()) return setFailure("nameRequired")
    if (!contact.trim()) return setFailure("contactRequired")
    setBusy(true)
    setFailure(null)
    try {
      const address = byEmail ? { email: contact.trim() } : { phone: contact.trim() }
      setSent(await invite(shopId, { ...address, displayName: name.trim(), profile }))
      onSent()
    } catch (e) {
      if (codeOf(e) === "auth.reauthentication-required") onReauth()
      else setFailure(teamError(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open={!hidden} onOpenChange={(open) => !open && !busy && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogTitle>{t("invite.title")}</DialogTitle>
        <DialogDescription>{t("invite.description")}</DialogDescription>
        {sent ? (
          <>
            <InvitationLink sent={sent} byEmail={byEmail} />
            <DialogFooter>
              <Button type="button" className="min-h-11" onClick={onClose}>
                {t("invite.done")}
              </Button>
            </DialogFooter>
          </>
        ) : (
          <form
            noValidate
            className="flex flex-col gap-3"
            onSubmit={(e) => {
              e.preventDefault()
              if (!busy) void submit()
            }}
          >
            <Field>
              <FieldLabel htmlFor="invite-name">{t("invite.name")}</FieldLabel>
              <Input
                id="invite-name"
                className="min-h-11"
                maxLength={80}
                autoFocus
                autoComplete="off"
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
            </Field>
            <Field>
              <FieldLabel htmlFor="invite-contact">{t("invite.contact")}</FieldLabel>
              <Input
                id="invite-contact"
                className="min-h-11"
                autoComplete="off"
                value={contact}
                onChange={(e) => setContact(e.target.value)}
              />
              <FieldDescription>{t("invite.contactHint")}</FieldDescription>
            </Field>
            <Field>
              <FieldLabel htmlFor="invite-profile">{t("invite.profile")}</FieldLabel>
              <select
                id="invite-profile"
                className="min-h-11 rounded-lg border border-border bg-card px-3 text-sm"
                value={profile}
                onChange={(e) => setProfile(e.target.value as Profile)}
              >
                {PROFILES.map((value) => (
                  <option key={value} value={value}>
                    {t(`profiles.${value}`)}
                  </option>
                ))}
              </select>
              <FieldDescription>{t(`profileHints.${profile}`)}</FieldDescription>
            </Field>
            {failure && <FieldError>{t(`errors.${failure}`)}</FieldError>}
            <DialogFooter>
              <Button type="button" variant="outline" className="min-h-11" disabled={busy} onClick={onClose}>
                {t("cancel")}
              </Button>
              <Button type="submit" className="min-h-11" disabled={busy}>
                {t(busy ? "invite.sending" : "invite.send")}
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  )
}
