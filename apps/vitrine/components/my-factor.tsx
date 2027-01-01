"use client"

import { useTranslations } from "next-intl"
import { useEffect, useRef, useState, type FormEvent } from "react"
import type { Failure, Result } from "../lib/api-session"
import { failureText } from "../lib/my-data-messages"
import type { Proof } from "../lib/sign-in"
import { Button, Field } from "./my-controls"

/** Code de la validation en deux étapes, ou code de secours. */
export function MyFactor({
  verify: verifyFactor,
  onVerified,
}: {
  verify: (proof: Proof) => Promise<Result<unknown>>
  onVerified: () => unknown
}) {
  const t = useTranslations("vitrine.myData")
  const factor = useTranslations("common.secondFactor")
  const [recovery, setRecovery] = useState(false)
  const [value, setValue] = useState("")
  const [failure, setFailure] = useState<Failure | null>(null)
  const [busy, setBusy] = useState(false)
  const input = useRef<HTMLInputElement>(null)
  const locked = failure?.code === "mfa.locked"
  const complete = recovery ? value.trim().length >= 8 : value.length === 6

  useEffect(() => input.current?.focus(), [recovery, failure])

  async function verify(event: FormEvent) {
    event.preventDefault()
    if (!complete || busy || locked) return
    setBusy(true)
    setFailure(null)
    try {
      const result = await verifyFactor(recovery ? { recoveryCode: value.trim() } : { code: value })
      if (result.ok) await onVerified()
      else {
        setValue("")
        setFailure(result.failure)
      }
    } catch {
      setFailure({ code: "unavailable" })
    } finally {
      setBusy(false)
    }
  }

  const message =
    failure &&
    (failure.code === "mfa.invalid-code"
      ? factor("invalid", { remaining: failure.remaining ?? 0 })
      : failureText(t, failure))

  return (
    <form noValidate className="flex w-full flex-col gap-3" onSubmit={(e) => void verify(e)}>
      <Field
        ref={input}
        id="my-factor"
        label={factor(recovery ? "recoveryLabel" : "codeLabel")}
        error={message}
        autoComplete={recovery ? "off" : "one-time-code"}
        inputMode={recovery ? "text" : "numeric"}
        maxLength={recovery ? 32 : 6}
        value={value}
        readOnly={locked}
        onChange={(e) => setValue(recovery ? e.target.value : e.target.value.replace(/\D/g, ""))}
      />
      <Button type="submit" disabled={locked || !complete || busy}>
        {factor("submit")}
      </Button>
      <Button
        variant="link"
        onClick={() => {
          setRecovery(!recovery)
          setValue("")
          setFailure(null)
        }}
      >
        {factor(recovery ? "useApp" : "useRecovery")}
      </Button>
    </form>
  )
}
