import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { failureMessage } from "../auth/messages"
import { AuthError } from "../auth/auth-api"
import { describeDevice } from "./device"
import { closeDevice, closeOtherDevices, codeOf, listDevices, type Device } from "./security-api"

const METHODS = ["sms", "email", "google"] as const

/** Les sessions ouvertes du compte, celle-ci d'abord. Ni ville ni adresse : elles ne sont pas conservées. */
export function DevicesCard() {
  const { t: translate, i18n } = useTranslation()
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.security.devices" })
  const [devices, setDevices] = useState<Device[]>()
  const [loadError, setLoadError] = useState<unknown>(null)
  const [failure, setFailure] = useState<unknown>(null)
  const [done, setDone] = useState<"closed" | "closedOthers" | null>(null)
  const [busy, setBusy] = useState(false)
  const status = useRef<HTMLParagraphElement>(null)

  async function load() {
    try {
      setDevices(await listDevices())
      setLoadError(null)
    } catch (error) {
      setLoadError(error)
    }
  }

  useEffect(() => {
    let active = true
    listDevices().then(
      (list) => active && setDevices(list),
      (error: unknown) => active && setLoadError(error),
    )
    return () => {
      active = false
    }
  }, [])

  // Le bouton utilisé disparaît avec l'appareil : le focus va sur le résultat.
  useEffect(() => {
    if (done) status.current?.focus()
  }, [done])

  async function run(action: () => Promise<void>, result: "closed" | "closedOthers") {
    setBusy(true)
    setFailure(null)
    setDone(null)
    try {
      await action()
      await load()
      setDone(result)
    } catch (error) {
      await load()
      // Déjà fermé ailleurs : la liste rechargée le dit.
      if (codeOf(error) !== "session.unknown") setFailure(error)
    } finally {
      setBusy(false)
    }
  }

  const nameOf = ({ userAgent }: Device) => {
    const { browser, system } = describeDevice(userAgent)
    if (browser && system) return t("on", { browser, system })
    return browser ?? system ?? t("unknown")
  }
  const date = (iso: string) => new Date(iso).toLocaleString(i18n.language, { dateStyle: "long", timeStyle: "short" })
  const message = (error: unknown) =>
    error instanceof AuthError
      ? failureMessage(error.failure, translate)
      : translate("backoffice.auth.errors.unavailable")
  const ordered = devices && [...devices].sort((a, b) => Number(b.current) - Number(a.current))

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>{t("title")}</h2>
        </CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-3 text-sm">
        {!devices && !loadError && <p className="text-muted-foreground">{t("loading")}</p>}
        {!!loadError && codeOf(loadError) === "auth.required" && (
          <Link to="/connexion" className="inline-flex min-h-11 items-center underline">
            {translate("backoffice.security.signIn")}
          </Link>
        )}
        {!!loadError && codeOf(loadError) !== "auth.required" && (
          <>
            <p role="alert">{t("loadFailed")}</p>
            <Button variant="outline" className="min-h-11" onClick={() => void load()}>
              {t("retry")}
            </Button>
          </>
        )}
        {ordered && (
          <ul className="flex w-full flex-col divide-y divide-border/60">
            {ordered.map((device) => (
              <li key={device.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div className="flex flex-col gap-1">
                  <p className="flex flex-wrap items-center gap-2 font-medium">
                    {nameOf(device)}
                    {device.current && <Badge variant="secondary">{t("current")}</Badge>}
                  </p>
                  <p className="text-muted-foreground">{t("lastUsed", { date: date(device.lastUsedAt) })}</p>
                  <p className="text-muted-foreground">
                    {t("since", {
                      date: date(device.createdAt),
                      method: t(`method.${METHODS.find((m) => device.methods.includes(m)) ?? "other"}`),
                    })}
                    {device.methods.includes("mfa") && ` · ${t("twoStep")}`}
                  </p>
                </div>
                {!device.current && (
                  <Button
                    variant="outline"
                    className="min-h-11"
                    disabled={busy}
                    aria-label={t("closeLabel", { device: nameOf(device) })}
                    onClick={() => void run(() => closeDevice(device.id), "closed")}
                  >
                    {t("close")}
                  </Button>
                )}
              </li>
            ))}
          </ul>
        )}
        {devices?.some((device) => !device.current) && (
          <Button
            variant="destructive"
            className="min-h-11"
            disabled={busy}
            onClick={() => void run(closeOtherDevices, "closedOthers")}
          >
            {t("closeOthers")}
          </Button>
        )}
        <p ref={status} role="status" tabIndex={-1}>
          {done ? t(done) : ""}
        </p>
        {!!failure && (
          <p role="alert" className="text-danger">
            {message(failure)}
          </p>
        )}
      </CardContent>
    </Card>
  )
}
