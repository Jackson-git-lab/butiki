import type { useTranslations } from "next-intl"
import type { Failure } from "./my-data"

type Translate = ReturnType<typeof useTranslations<"vitrine.myData">>

/** Texte d'un refus de connexion ou d'export, dans la langue de la boutique. */
export function failureText(t: Translate, { code, remaining, wait }: Failure): string {
  const minutes = Math.ceil((wait ?? 15 * 60) / 60)
  switch (code) {
    case "email.invalid":
      return t("errors.email")
    case "email.disposable":
      return t("errors.emailDisposable")
    case "otp.invalid":
      return t("errors.codeInvalid", { remaining: remaining ?? 0 })
    case "otp.expired":
      return t("errors.codeExpired")
    case "otp.locked":
    case "mfa.locked":
      return t("errors.locked", { minutes })
    case "otp.too-many":
      return t("errors.tooMany", { minutes })
    case "sms.unavailable":
      return t("errors.sms")
    case "account.suspended":
      return t("errors.suspended")
    case "account.erasing":
      return t("errors.erasing")
    case "privacy.export-limit":
      return t("errors.exportLimit", { hours: Math.max(1, Math.ceil((wait ?? 0) / 3600)) })
    default:
      return t("errors.unavailable")
  }
}
