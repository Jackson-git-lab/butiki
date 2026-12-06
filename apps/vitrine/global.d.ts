import type { Locale, Messages } from "@butiki/i18n"

declare module "next-intl" {
  interface AppConfig {
    Locale: Locale
    Messages: Pick<Messages, "common" | "vitrine">
  }
}
