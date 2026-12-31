"use client"

import { SecondFactorForm } from "@butiki/ui/components/second-factor-form"
import { useTranslations } from "next-intl"
import { verifyFactor } from "../app/boutique/[slug]/(shop)/mes-donnees/actions"
import type { Failure } from "../lib/my-data"
import { failureText } from "../lib/my-data-messages"

/** Code de la validation en deux étapes, ou code de secours. */
export function MyFactor({ onVerified }: { onVerified: () => unknown }) {
  const t = useTranslations("vitrine.myData")
  const factor = useTranslations("common.secondFactor")
  return (
    <SecondFactorForm
      labels={{
        code: factor("codeLabel"),
        recovery: factor("recoveryLabel"),
        submit: factor("submit"),
        useRecovery: factor("useRecovery"),
        useApp: factor("useApp"),
      }}
      onSubmit={async (proof) => {
        const result = await verifyFactor(proof)
        if (!result.ok) throw result.failure
      }}
      onVerified={onVerified}
      errorMessage={(failure) => {
        const { code = "unavailable", remaining, wait } = failure as Partial<Failure>
        if (code === "mfa.invalid-code") return factor("invalid", { remaining: remaining ?? 0 })
        return failureText(t, { code, wait })
      }}
      isLocked={(failure) => (failure as Partial<Failure>).code === "mfa.locked"}
    />
  )
}
