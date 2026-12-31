import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@butiki/ui/components/ui/dialog"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { SITE_URL } from "../api"
import { ReauthDialog } from "../auth/reauth-dialog"
import { formatDay } from "../subscription/dates"
import {
  cancelDeletion,
  codeOf,
  deletionError,
  deletionState,
  requestDeletion,
  type Deletion,
  type DeletionError,
} from "./deletion-api"

const REASONS = {
  "shop-open": "shopOpen",
  "shop-not-purged": "shopNotPurged",
  "orders-in-progress": "ordersInProgress",
  "platform-role": "platformRole",
} as const

/**
 * Supprimer son compte : la demande, son état avec ce qui la retient, et l'annulation. Les motifs ne sont connus
 * qu'une fois la demande traitée : avant cela, le texte dit ce qui est attendu d'un commerçant.
 */
export function DeletionCard() {
  const { t: translate, i18n } = useTranslation()
  const { t } = useTranslation(undefined, { keyPrefix: "common.accountDeletion" })
  const [deletion, setDeletion] = useState<Deletion>()
  const [loadError, setLoadError] = useState<DeletionError | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [reauth, setReauth] = useState(false)
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<DeletionError | null>(null)
  const status = useRef<HTMLParagraphElement>(null)
  const alert = useRef<HTMLParagraphElement>(null)
  // Après un geste, le focus va sur le nouvel état : le bouton utilisé a parfois disparu.
  const focusStatus = useRef(false)

  async function load() {
    try {
      const state = await deletionState()
      setDeletion(state)
      setLoadError(null)
      return state
    } catch (error) {
      setLoadError(deletionError(error))
      return undefined
    }
  }

  useEffect(() => {
    let active = true
    deletionState().then(
      (state) => active && setDeletion(state),
      (error: unknown) => active && setLoadError(deletionError(error)),
    )
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (failure) alert.current?.focus()
  }, [failure])

  useEffect(() => {
    if (focusStatus.current && !confirming && status.current) {
      status.current.focus()
      focusStatus.current = false
    }
  }, [deletion, confirming])

  async function submit() {
    setBusy(true)
    setFailure(null)
    try {
      const { executeAt } = await requestDeletion()
      focusStatus.current = true
      setDeletion({
        available: true,
        request: { status: "REQUESTED", requestedAt: new Date().toISOString(), executeAt, reasons: [] },
      })
      setConfirming(false)
    } catch (error) {
      const code = codeOf(error)
      if (code === "auth.reauthentication-required" || code === "mfa.required") {
        setConfirming(false)
        setReauth(true)
      } else if (code === "privacy.already-requested") {
        focusStatus.current = true
        await load()
        setConfirming(false)
      } else {
        const reason = deletionError(error)
        // Désactivée entre-temps : la carte le dit, mieux qu'un message de serveur muet.
        if (reason === "unavailable" && (await load())?.available === false) setConfirming(false)
        else setFailure(reason)
      }
    } finally {
      setBusy(false)
    }
  }

  async function cancel() {
    setBusy(true)
    setFailure(null)
    try {
      await cancelDeletion()
      focusStatus.current = true
      setDeletion((d) => d && { ...d, request: d.request && { ...d.request, status: "CANCELLED", reasons: [] } })
    } catch (error) {
      await load()
      setFailure(deletionError(error))
    } finally {
      setBusy(false)
    }
  }

  const request = deletion?.request
  const pending = request?.status === "REQUESTED" || request?.status === "RUNNING"
  const canRequest = !!deletion?.available && !pending && request?.status !== "COMPLETED"
  const day = (iso: string) => formatDay(iso, i18n.language)
  const error = failure && (
    <p ref={alert} role="alert" tabIndex={-1} className="text-sm text-danger">
      {t(`errors.${failure}`)}
    </p>
  )

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>{t("title")}</h2>
        </CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-3 text-sm">
        {!deletion && !loadError && <p className="text-muted-foreground">{t("loading")}</p>}
        {!deletion && loadError === "signedOut" && (
          <>
            <p>{t("errors.signedOut")}</p>
            <Link to="/connexion" className="inline-flex min-h-11 items-center underline">
              {translate("backoffice.account.signIn")}
            </Link>
          </>
        )}
        {!deletion && loadError && loadError !== "signedOut" && (
          <>
            <p>{t("loadFailed")}</p>
            <Button variant="outline" className="min-h-11" onClick={() => void load()}>
              {t("retry")}
            </Button>
          </>
        )}
        {request && (
          <p ref={status} tabIndex={-1} className="font-medium">
            {t(`status.${request.status.toLowerCase() as Lowercase<typeof request.status>}`, {
              requested: day(request.requestedAt),
              date: day(request.executeAt),
            })}
          </p>
        )}
        {request && request.reasons.length > 0 && (
          <div>
            <p>{t("waiting")}</p>
            <ul className="list-disc pl-5 text-muted-foreground">
              {request.reasons.map((reason) => (
                <li key={reason}>{t(`reasons.${REASONS[reason as keyof typeof REASONS] ?? "other"}`)}</li>
              ))}
            </ul>
          </div>
        )}
        {deletion && !deletion.available && (
          <>
            <p>{t(pending ? "paused" : "unavailable")}</p>
            {!pending && (
              <a href={`${SITE_URL}/confidentialite`} className="inline-flex min-h-11 items-center underline">
                {t("privacy")}
              </a>
            )}
          </>
        )}
        {request?.status === "REQUESTED" && (
          <Button variant="outline" className="min-h-11" disabled={busy} onClick={() => void cancel()}>
            {t("cancel")}
          </Button>
        )}
        {canRequest && (
          <>
            <p className="text-muted-foreground">{t("shopFirst")}</p>
            <Button
              variant="destructive"
              className="min-h-11"
              onClick={() => {
                setFailure(null)
                setConfirming(true)
              }}
            >
              {t("open")}
            </Button>
          </>
        )}
        {!confirming && error}
      </CardContent>

      <Dialog open={confirming} onOpenChange={(open) => !open && !busy && setConfirming(false)}>
        <DialogContent
          className="max-h-[90svh] overflow-y-auto sm:max-w-md"
          onCloseAutoFocus={(event) => {
            if (!focusStatus.current || !status.current) return
            event.preventDefault()
            status.current.focus()
            focusStatus.current = false
          }}
        >
          <DialogHeader>
            <DialogTitle>{t("confirmTitle")}</DialogTitle>
            <DialogDescription>{t("confirmIntro")}</DialogDescription>
          </DialogHeader>
          <div className="flex flex-col gap-3 text-sm">
            <div>
              <p className="font-medium">{t("erasedTitle")}</p>
              <p className="text-muted-foreground">{t("erasedList")}</p>
            </div>
            <div>
              <p className="font-medium">{t("keptTitle")}</p>
              <p className="text-muted-foreground">{t("keptList")}</p>
            </div>
          </div>
          {error}
          <DialogFooter>
            <Button variant="outline" className="min-h-11" disabled={busy} onClick={() => setConfirming(false)}>
              {t("keep")}
            </Button>
            <Button variant="destructive" className="min-h-11" disabled={busy} onClick={() => void submit()}>
              {t(busy ? "sending" : "confirm")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
      {reauth && (
        <ReauthDialog
          onVerified={() => {
            setReauth(false)
            setConfirming(true)
            void submit()
          }}
          onCancel={() => setReauth(false)}
        />
      )}
    </Card>
  )
}
