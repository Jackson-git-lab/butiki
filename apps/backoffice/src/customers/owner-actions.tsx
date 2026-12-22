import { Button } from "@butiki/ui/components/ui/button"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@butiki/ui/components/ui/dialog"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import {
  displayName,
  downloadJson,
  eraseCustomer,
  errorKey,
  exportCustomer,
  type Customer,
  type CustomerErasure,
  type ErrorKey,
} from "./customers-api"

type Props = { shopId: string; customer: Customer; onErased: (result: CustomerErasure) => void }

/** Export et effacement : réservés au propriétaire, l'API répond 403 à un employé. */
export function OwnerActions({ shopId, customer, onErased }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const [exporting, setExporting] = useState(false)
  const [failure, setFailure] = useState<ErrorKey | null>(null)
  const [step, setStep] = useState<0 | 1 | 2>(0)
  const [erasing, setErasing] = useState(false)
  const [eraseFailure, setEraseFailure] = useState<ErrorKey | null>(null)

  async function runExport() {
    setExporting(true)
    setFailure(null)
    try {
      downloadJson(await exportCustomer(shopId, customer.id), `client-${customer.id}.json`)
      toast.success(t("owner.exported"))
    } catch (err) {
      setFailure(errorKey(err))
    } finally {
      setExporting(false)
    }
  }

  async function erase() {
    setErasing(true)
    setEraseFailure(null)
    try {
      const result = await eraseCustomer(shopId, customer.id)
      setStep(0)
      onErased(result)
    } catch (err) {
      setEraseFailure(errorKey(err))
      setStep(1)
    } finally {
      setErasing(false)
    }
  }

  const close = () => {
    if (erasing) return
    setStep(0)
    setEraseFailure(null)
  }

  return (
    <div className="flex flex-col gap-3">
      <p className="text-sm text-muted-foreground">{t("owner.description")}</p>
      <div className="flex flex-wrap gap-2">
        <Button variant="outline" className="min-h-11" disabled={exporting} onClick={() => void runExport()}>
          {exporting ? t("owner.exporting") : t("owner.export")}
        </Button>
        <Button variant="destructive" className="min-h-11" onClick={() => setStep(1)}>
          {t("owner.erase")}
        </Button>
      </div>
      {failure && (
        <p role="alert" className="text-sm text-danger">
          {t(failure)}
        </p>
      )}

      <Dialog open={step > 0} onOpenChange={(open) => !open && close()}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>
              {t(step === 2 ? "erase.confirmTitle" : "erase.title", { name: displayName(customer) ?? "" })}
            </DialogTitle>
            <DialogDescription>{t(step === 2 ? "erase.confirmIntro" : "erase.intro")}</DialogDescription>
          </DialogHeader>
          {step === 1 && (
            <div className="flex flex-col gap-3 text-sm">
              <div>
                <p className="font-medium">{t("erase.erasedTitle")}</p>
                <p className="text-muted-foreground">{t("erase.erasedList")}</p>
              </div>
              <div>
                <p className="font-medium">{t("erase.keptTitle")}</p>
                <p className="text-muted-foreground">{t("erase.keptList")}</p>
              </div>
            </div>
          )}
          {eraseFailure && (
            <p role="alert" className="text-sm text-danger">
              {t(eraseFailure)}
            </p>
          )}
          <DialogFooter>
            {step === 1 ? (
              <>
                <DialogClose asChild>
                  <Button type="button" variant="outline" className="min-h-11">
                    {t("erase.cancel")}
                  </Button>
                </DialogClose>
                <Button variant="destructive" className="min-h-11" onClick={() => setStep(2)}>
                  {t("erase.continue")}
                </Button>
              </>
            ) : (
              <>
                <Button variant="outline" className="min-h-11" disabled={erasing} onClick={() => setStep(1)}>
                  {t("erase.back")}
                </Button>
                <Button variant="destructive" className="min-h-11" disabled={erasing} onClick={() => void erase()}>
                  {erasing ? t("erase.erasing") : t("erase.confirm")}
                </Button>
              </>
            )}
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
