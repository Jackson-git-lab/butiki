"use client"

import { Button } from "@butiki/ui/components/ui/button"
import { useTranslations } from "next-intl"
import { useState } from "react"
import { stopSmsOffers } from "./actions"

/** Le désabonnement demande un geste : ouvrir le lien (ou son aperçu) ne suffit pas. */
export function StopForm({
  slug,
  token,
  shop,
  subscribed,
}: {
  slug: string
  token: string
  shop: string
  subscribed: boolean
}) {
  const t = useTranslations("vitrine.unsubscribe")
  const [state, setState] = useState<"ask" | "busy" | "done" | "failed">(subscribed ? "ask" : "done")

  if (state === "done") return <p role="status">{t("done", { shop })}</p>

  async function stop() {
    setState("busy")
    setState((await stopSmsOffers(slug, token).catch(() => false)) ? "done" : "failed")
  }

  return (
    <div className="flex flex-col gap-3">
      <p>{t("question", { shop })}</p>
      <p className="text-sm text-muted-foreground">{t("note")}</p>
      <Button className="min-h-11 self-start" disabled={state === "busy"} onClick={() => void stop()}>
        {t("confirm")}
      </Button>
      {state === "failed" && (
        <p role="alert" className="text-sm text-danger">
          {t("failed")}
        </p>
      )}
    </div>
  )
}
