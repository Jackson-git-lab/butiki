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
import { blockedErrorKey, blockPhone, unblockPhone, type BlockedErrorKey } from "./blocked-phones-api"

type Props = { shopId: string; phone: string; blockedId?: string; onChange: (blockedId: string | undefined) => void }

/** Bloquer le numéro d'un client, avec confirmation, ou lever le blocage. */
export function BlockPhone({ shopId, phone, blockedId, onChange }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<BlockedErrorKey | null>(null)

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setFailure(null)
    try {
      await action()
    } catch (error) {
      setFailure(blockedErrorKey(error))
    } finally {
      setBusy(false)
      setConfirming(false)
    }
  }

  const block = () =>
    run(async () => {
      const block = await blockPhone(shopId, phone)
      onChange(block.id)
      toast.success(t("blocked.blocked"))
    })

  const unblock = (id: string) =>
    run(async () => {
      await unblockPhone(shopId, id)
      onChange(undefined)
      toast.success(t("blocked.unblocked"))
    })

  return (
    <div className="flex flex-col gap-2">
      {blockedId ? (
        <>
          <p className="text-danger">{t("blocked.status")}</p>
          <Button variant="outline" className="min-h-11 w-full" disabled={busy} onClick={() => void unblock(blockedId)}>
            {t("blocked.unblock")}
          </Button>
        </>
      ) : (
        <Button variant="outline" className="min-h-11 w-full" onClick={() => setConfirming(true)}>
          {t("blocked.block")}
        </Button>
      )}
      {failure && (
        <p role="alert" className="text-danger">
          {t(failure)}
        </p>
      )}
      <Dialog open={confirming} onOpenChange={(open) => !open && !busy && setConfirming(false)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t("blocked.confirmTitle", { phone })}</DialogTitle>
            <DialogDescription>{t("blocked.confirmIntro")}</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="outline" className="min-h-11">
                {t("blocked.cancel")}
              </Button>
            </DialogClose>
            <Button variant="destructive" className="min-h-11" disabled={busy} onClick={() => void block()}>
              {t("blocked.add")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
