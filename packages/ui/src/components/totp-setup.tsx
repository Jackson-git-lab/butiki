import QRCode from "qrcode"
import { useEffect, useState } from "react"
import { Button } from "./ui/button"
import { Field, FieldLabel } from "./ui/field"
import { Input } from "./ui/input"

export interface TotpEnrollmentLabels {
  scan: string
  qr: string
  manual: string
  code: string
  submit: string
}

/**
 * Enregistrement du secret dans l'application d'authentification : QR code, clé à saisir à la main, puis premier
 * code. L'application affiche ses propres erreurs ; le champ est vidé après chaque envoi.
 */
export function TotpEnrollment({
  otpauthUri,
  secret,
  labels,
  busy,
  onSubmit,
}: {
  otpauthUri: string
  secret: string
  labels: TotpEnrollmentLabels
  busy: boolean
  onSubmit: (code: string) => Promise<unknown>
}) {
  const [code, setCode] = useState("")

  return (
    <form
      noValidate
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (code.length === 6 && !busy) void onSubmit(code).finally(() => setCode(""))
      }}
    >
      <p className="text-sm">{labels.scan}</p>
      <Qr value={otpauthUri} label={labels.qr} />
      <p className="text-sm">
        {labels.manual} <code className="break-all select-all">{secret}</code>
      </p>
      <Field>
        <FieldLabel htmlFor="totp-code">{labels.code}</FieldLabel>
        <Input
          id="totp-code"
          className="min-h-11 text-base"
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
        />
      </Field>
      <Button type="submit" className="min-h-11" disabled={code.length !== 6 || busy}>
        {labels.submit}
      </Button>
    </form>
  )
}

/** Codes de secours, montrés une seule fois ; le bouton dit qu'ils sont enregistrés. */
export function RecoveryCodeList({
  codes,
  labels,
  onSaved,
}: {
  codes: string[]
  labels: { list: string; hint: string; saved: string }
  onSaved: () => void
}) {
  return (
    <div className="flex flex-col gap-3">
      <p className="text-sm">{labels.hint}</p>
      <ul aria-label={labels.list} className="grid grid-cols-2 gap-2 font-mono text-sm select-all">
        {codes.map((value) => (
          <li key={value}>{value}</li>
        ))}
      </ul>
      <Button className="min-h-11" onClick={onSaved}>
        {labels.saved}
      </Button>
    </div>
  )
}

/** QR code généré dans le navigateur : le secret ne part vers aucun service. */
function Qr({ value, label }: { value: string; label: string }) {
  const [svg, setSvg] = useState("")
  useEffect(() => {
    let active = true
    void QRCode.toString(value, { type: "svg", errorCorrectionLevel: "M", margin: 2 }).then(
      (result) => active && setSvg(result),
    )
    return () => {
      active = false
    }
  }, [value])
  return (
    <div
      role="img"
      aria-label={label}
      className="mx-auto size-52 bg-white [&>svg]:size-full"
      dangerouslySetInnerHTML={{ __html: svg }}
    />
  )
}
