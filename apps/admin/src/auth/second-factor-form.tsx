import { Button } from "@butiki/ui/components/ui/button"
import { useMutation } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { verifySecondFactor } from "./auth-api"
import { CONTROL, Failure } from "./auth-screen"
import { isProblem } from "./messages"
import { useReloadSession } from "./session"

/** Code de l'application, ou code de secours. Le serveur compte les essais et bloque le compte. */
export function SecondFactorForm({ onVerified }: { onVerified: () => unknown }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.auth.secondFactor" })
  const reload = useReloadSession()
  const [recovery, setRecovery] = useState(false)
  const [value, setValue] = useState("")
  const verifying = useMutation({
    mutationFn: () => verifySecondFactor(recovery ? { recoveryCode: value.trim() } : { code: value }),
    onSuccess: onVerified,
    onError: (error) => {
      setValue("")
      // La session n'existe plus : relire son état ramène à la connexion.
      if (["session.missing", "session.invalid", "session.reused"].some((code) => isProblem(error, code))) {
        void reload()
      }
    },
  })
  const locked = isProblem(verifying.error, "mfa.locked")
  const complete = recovery ? value.trim().length >= 8 : value.length === 6

  return (
    <form
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (complete && !verifying.isPending) verifying.mutate()
      }}
    >
      <label className="flex flex-col gap-1 text-sm font-medium">
        {recovery ? t("recoveryLabel") : t("codeLabel")}
        <input
          // La clé vide le champ et lui rend le focus quand on change de moyen.
          key={String(recovery)}
          className={CONTROL}
          autoFocus
          autoComplete={recovery ? "off" : "one-time-code"}
          inputMode={recovery ? "text" : "numeric"}
          maxLength={recovery ? 32 : 6}
          value={value}
          disabled={locked}
          onChange={(e) => setValue(recovery ? e.target.value : e.target.value.replace(/\D/g, ""))}
        />
      </label>
      {verifying.isError && <Failure error={verifying.error} />}
      <Button type="submit" className="min-h-11" disabled={locked || !complete || verifying.isPending}>
        {t("submit")}
      </Button>
      <Button
        type="button"
        variant="link"
        className="min-h-11"
        onClick={() => {
          setRecovery(!recovery)
          setValue("")
          verifying.reset()
        }}
      >
        {recovery ? t("useApp") : t("useRecovery")}
      </Button>
    </form>
  )
}
