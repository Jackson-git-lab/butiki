import type { useTranslation } from "react-i18next"
import type { AuthFailure } from "./auth-api"

type TFunction = ReturnType<typeof useTranslation<"translation">>["t"]

/** Texte à afficher pour un échec, dans la langue de l'interface. */
export function failureMessage(failure: AuthFailure, t: TFunction): string {
  if (failure.kind === "offline") return t("backoffice.auth.errors.offline")
  if (failure.kind === "unavailable") return t("backoffice.auth.errors.unavailable")
  const wait = failure.retryAfterSeconds ?? 15 * 60
  switch (failure.code) {
    case "otp.invalid":
      return t("backoffice.auth.errors.codeInvalid", { remaining: failure.remainingAttempts ?? 0 })
    case "otp.expired":
      return t("backoffice.auth.errors.codeExpired")
    case "otp.locked":
      return lockedMessage(wait, t)
    case "mfa.invalid-code":
      return t("common.secondFactor.invalid", { remaining: failure.remainingAttempts ?? 0 })
    case "mfa.locked":
      return lockedMessage(wait, t)
    case "otp.too-many":
    case "otp.resend-too-soon":
      return t("backoffice.auth.errors.tooManyMinutes", { minutes: Math.ceil(wait / 60) })
    case "email.invalid":
      return t("backoffice.auth.errors.emailInvalid")
    case "email.disposable":
      return t("backoffice.auth.errors.emailDisposable")
    case "account.erasing":
      return t("backoffice.auth.errors.erasing")
    case "account.suspended":
      return t("backoffice.auth.errors.suspended")
    case "phone.taken":
      return t("backoffice.wizard.errors.phoneTaken")
    default:
      return t("backoffice.auth.errors.unavailable")
  }
}

/** Blocage après 5 codes faux : 15 min, puis deux fois plus à chaque fois, jusqu'à 24 h. */
export function lockedMessage(seconds: number, t: TFunction): string {
  return seconds >= 3600
    ? t("backoffice.auth.errors.lockedHours", { hours: Math.ceil(seconds / 3600) })
    : t("backoffice.auth.errors.lockedMinutes", { minutes: Math.ceil(seconds / 60) })
}

/** Erreur renvoyée par le retour de Google (`?auth_error=`). */
export function googleErrorMessage(code: string, t: TFunction): string {
  switch (code) {
    case "google.cancelled":
      return t("backoffice.auth.errors.googleCancelled")
    case "google.email-unverified":
      return t("backoffice.auth.errors.googleEmailUnverified")
    case "google.invalid-state":
      return t("backoffice.auth.errors.googleExpired")
    case "account.erasing":
      return t("backoffice.auth.errors.erasing")
    case "account.suspended":
      return t("backoffice.auth.errors.suspended")
    default:
      return t("backoffice.auth.errors.googleFailed")
  }
}
