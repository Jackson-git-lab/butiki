import { Button } from "@butiki/ui/components/ui/button"
import { Input } from "@butiki/ui/components/ui/input"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import type { InvitationSent } from "./team-api"

/** Le lien n'est rendu qu'une fois : le propriétaire le partage ou le copie tout de suite. */
export function InvitationLink({ sent, byEmail }: { sent: InvitationSent; byEmail: boolean }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.team.link" })
  const [copied, setCopied] = useState(false)

  async function copy() {
    try {
      await navigator.clipboard.writeText(sent.link)
      setCopied(true)
    } catch {
      // Copie refusée par le navigateur : le champ reste sélectionnable.
      setCopied(false)
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <p role="status" className="text-sm">
        {t(!sent.emailed ? "share" : byEmail ? "emailed" : "texted")}
      </p>
      <Input
        readOnly
        aria-label={t("label")}
        className="min-h-11"
        value={sent.link}
        onFocus={(e) => e.currentTarget.select()}
      />
      <div className="flex flex-wrap gap-2">
        <Button type="button" variant="outline" className="min-h-11" onClick={() => void copy()}>
          {t(copied ? "copied" : "copy")}
        </Button>
        <Button asChild variant="outline" className="min-h-11">
          <a
            href={`https://wa.me/?text=${encodeURIComponent(t("message", { link: sent.link }))}`}
            target="_blank"
            rel="noreferrer"
          >
            {t("whatsapp")}
          </a>
        </Button>
      </div>
    </div>
  )
}
