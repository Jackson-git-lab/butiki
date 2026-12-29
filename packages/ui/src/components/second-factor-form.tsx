import { useState } from "react"
import { Button } from "./ui/button"
import { Field, FieldError, FieldLabel } from "./ui/field"
import { Input } from "./ui/input"

export type SecondFactorProof = { code: string } | { recoveryCode: string }

export interface SecondFactorLabels {
  code: string
  recovery: string
  submit: string
  useRecovery: string
  useApp: string
}

/**
 * Code de l'application d'authentification, ou code de secours. Le serveur compte les essais et bloque le compte :
 * l'application traduit ses refus et dit quand la saisie est bloquée.
 */
export function SecondFactorForm({
  labels,
  onSubmit,
  onVerified,
  errorMessage,
  isLocked,
}: {
  labels: SecondFactorLabels
  onSubmit: (proof: SecondFactorProof) => Promise<unknown>
  onVerified: () => unknown
  errorMessage: (error: unknown) => string
  isLocked: (error: unknown) => boolean
}) {
  const [recovery, setRecovery] = useState(false)
  const [value, setValue] = useState("")
  const [failure, setFailure] = useState<{ error: unknown } | null>(null)
  const [busy, setBusy] = useState(false)
  const locked = !!failure && isLocked(failure.error)
  const complete = recovery ? value.trim().length >= 8 : value.length === 6

  async function verify() {
    setBusy(true)
    setFailure(null)
    try {
      await onSubmit(recovery ? { recoveryCode: value.trim() } : { code: value })
      await onVerified()
    } catch (error) {
      setValue("")
      setFailure({ error })
    } finally {
      setBusy(false)
    }
  }

  return (
    <form
      noValidate
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (complete && !busy && !locked) void verify()
      }}
    >
      <Field data-invalid={!!failure || undefined}>
        <FieldLabel htmlFor="second-factor">{recovery ? labels.recovery : labels.code}</FieldLabel>
        <Input
          // La clé vide le champ et lui rend le focus quand on change de moyen.
          key={String(recovery)}
          id="second-factor"
          className="min-h-11 text-base"
          autoFocus
          autoComplete={recovery ? "off" : "one-time-code"}
          inputMode={recovery ? "text" : "numeric"}
          maxLength={recovery ? 32 : 6}
          value={value}
          disabled={locked}
          onChange={(e) => setValue(recovery ? e.target.value : e.target.value.replace(/\D/g, ""))}
          aria-invalid={!!failure || undefined}
        />
        {failure && <FieldError>{errorMessage(failure.error)}</FieldError>}
      </Field>
      <Button type="submit" className="min-h-11" disabled={locked || !complete || busy}>
        {labels.submit}
      </Button>
      <Button
        type="button"
        variant="link"
        className="min-h-11"
        onClick={() => {
          setRecovery(!recovery)
          setValue("")
          setFailure(null)
        }}
      >
        {recovery ? labels.useApp : labels.useRecovery}
      </Button>
    </form>
  )
}
