import type { useTranslation } from "react-i18next"
import { AuthError } from "./auth-api"

type TFunction = ReturnType<typeof useTranslation<"translation">>["t"]

/** Texte à afficher pour un échec, dans la langue de l'interface : le code, jamais le texte du serveur. */
export function failureMessage(error: unknown, t: TFunction): string {
  if (!(error instanceof AuthError)) return t("backoffice.auth.errors.unavailable")
  const failure = error.failure
  if (failure.kind === "offline") return t("backoffice.auth.errors.offline")
  if (failure.kind === "unavailable") return t("backoffice.auth.errors.unavailable")
  const wait = failure.retryAfterSeconds ?? 15 * 60
  switch (failure.code) {
    case "otp.invalid":
      return t("backoffice.auth.errors.codeInvalid", { remaining: failure.remainingAttempts ?? 0 })
    case "mfa.invalid-code":
      return t("common.secondFactor.invalid", { remaining: failure.remainingAttempts ?? 0 })
    case "otp.expired":
      return t("backoffice.auth.errors.codeExpired")
    case "otp.locked":
    case "mfa.locked":
      return wait >= 3600
        ? t("backoffice.auth.errors.lockedHours", { hours: Math.ceil(wait / 3600) })
        : t("backoffice.auth.errors.lockedMinutes", { minutes: Math.ceil(wait / 60) })
    case "otp.too-many":
    case "otp.resend-too-soon":
      return t("backoffice.auth.errors.tooManyMinutes", { minutes: Math.ceil(wait / 60) })
    case "phone.invalid":
      return t("admin.auth.errors.phoneInvalid")
    case "email.invalid":
      return t("backoffice.auth.errors.emailInvalid")
    case "email.disposable":
      return t("backoffice.auth.errors.emailDisposable")
    case "account.erasing":
      return t("backoffice.auth.errors.erasing")
    case "account.suspended":
      return t("backoffice.auth.errors.suspended")
    case "mfa.setup-expired":
      return t("admin.auth.errors.setupExpired")
    case "session.missing":
    case "session.invalid":
    case "session.reused":
      return t("admin.auth.errors.sessionLost")
    default:
      return t("backoffice.auth.errors.unavailable")
  }
}

export const isProblem = (error: unknown, code: string) =>
  error instanceof AuthError && error.failure.kind === "problem" && error.failure.code === code
