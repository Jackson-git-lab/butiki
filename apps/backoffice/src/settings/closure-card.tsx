import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@butiki/ui/components/ui/dialog"
import { Field, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { AuthError } from "../auth/auth-api"
import { ReauthDialog } from "../auth/reauth-dialog"
import { closeShop } from "./closure-api"
import type { Shop } from "./settings-api"

type ErrorKey = "errors.generic" | "errors.offline" | "errors.ordersInProgress" | "errors.nameMismatch"

const codeOf = (error: unknown) =>
  error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : null

function errorKey(error: unknown): ErrorKey {
  if (error instanceof AuthError && error.failure.kind === "offline") return "errors.offline"
  switch (codeOf(error)) {
    case "shop.orders-in-progress":
      return "errors.ordersInProgress"
    case "shop.name-mismatch":
      return "errors.nameMismatch"
    default:
      return "errors.generic"
  }
}

/** Fermer la boutique, en deux étapes : ce qui est effacé et gardé, puis le nom à retaper. */
export function ClosureCard({ shop, onClosed }: { shop: Shop; onClosed: () => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.settings.closure" })
  const [step, setStep] = useState<0 | 1 | 2>(0)
  const [name, setName] = useState("")
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<ErrorKey | null>(null)
  const [reauth, setReauth] = useState(false)
  const matches = name.trim() === shop.name

  async function submit() {
    setBusy(true)
    setFailure(null)
    try {
      await closeShop(shop.id!, name.trim())
      setStep(0)
      onClosed()
    } catch (e) {
      if (codeOf(e) === "auth.reauthentication-required") {
        setStep(0)
        setReauth(true)
      } else {
        setFailure(errorKey(e))
      }
    } finally {
      setBusy(false)
    }
  }

  const open = () => {
    setName("")
    setFailure(null)
    setStep(1)
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent>
        <Button variant="destructive" className="min-h-11" onClick={open}>
          {t("open")}
        </Button>
      </CardContent>
      {reauth && (
        <ReauthDialog
          onVerified={() => {
            setReauth(false)
            setStep(2)
            void submit()
          }}
          onCancel={() => setReauth(false)}
        />
      )}

      <Dialog open={step > 0} onOpenChange={(value) => !value && !busy && setStep(0)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t(step === 2 ? "confirmTitle" : "dialogTitle", { name: shop.name ?? "" })}</DialogTitle>
            <DialogDescription>{t(step === 2 ? "confirmIntro" : "intro")}</DialogDescription>
          </DialogHeader>
          {step === 1 && (
            <>
              <div className="flex flex-col gap-3 text-sm">
                <div>
                  <p className="font-medium">{t("erasedTitle")}</p>
                  <p className="text-muted-foreground">{t("erasedList")}</p>
                </div>
                <div>
                  <p className="font-medium">{t("keptTitle")}</p>
                  <p className="text-muted-foreground">{t("keptList")}</p>
                </div>
                <p>{t("export")}</p>
              </div>
              <DialogFooter>
                <DialogClose asChild>
                  <Button type="button" variant="outline" className="min-h-11">
                    {t("cancel")}
                  </Button>
                </DialogClose>
                <Button variant="destructive" className="min-h-11" onClick={() => setStep(2)}>
                  {t("continue")}
                </Button>
              </DialogFooter>
            </>
          )}
          {step === 2 && (
            <form
              noValidate
              className="flex flex-col gap-3"
              onSubmit={(e) => {
                e.preventDefault()
                if (matches && !busy) void submit()
              }}
            >
              <Field data-invalid={!!failure || undefined}>
                <FieldLabel htmlFor="closure-name">{t("nameLabel", { name: shop.name ?? "" })}</FieldLabel>
                <Input
                  id="closure-name"
                  className="min-h-11"
                  autoFocus
                  autoComplete="off"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  aria-invalid={!!failure || undefined}
                />
                {failure && <FieldError>{t(failure)}</FieldError>}
              </Field>
              {failure === "errors.ordersInProgress" && (
                <Link to="/commandes" className="text-sm underline">
                  {t("seeOrders")}
                </Link>
              )}
              <DialogFooter>
                <Button type="button" variant="outline" className="min-h-11" disabled={busy} onClick={() => setStep(1)}>
                  {t("back")}
                </Button>
                <Button type="submit" variant="destructive" className="min-h-11" disabled={busy || !matches}>
                  {busy ? t("closing") : t("confirm")}
                </Button>
              </DialogFooter>
            </form>
          )}
        </DialogContent>
      </Dialog>
    </Card>
  )
}
