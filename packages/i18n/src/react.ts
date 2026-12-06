import { createInstance, type i18n } from "i18next"
import ICU from "i18next-icu"
import { initReactI18next } from "react-i18next"
import { defaultLocale, messages, type Locale, type Messages } from "./index"

declare module "i18next" {
  interface CustomTypeOptions {
    resources: { translation: Messages }
  }
}

const STORAGE_KEY = "butiki.langue"

/** Langue choisie dans l'interface, gardée d'une visite à l'autre. */
export const storedLocale = () => (typeof localStorage === "undefined" ? null : localStorage.getItem(STORAGE_KEY))

/**
 * Instance i18next pour les applications React (back-office, administration).
 * Les messages sont au format ICU, le même que celui de next-intl dans la vitrine : un seul format pour tous les textes.
 */
export function createI18n(locale: Locale): i18n {
  const instance = createInstance()
  void instance
    .use(ICU)
    .use(initReactI18next)
    .init({
      lng: locale,
      fallbackLng: defaultLocale,
      resources: { fr: { translation: messages.fr }, en: { translation: messages.en } },
      // Les dictionnaires sont dans le paquet : pas de chargement réseau, l'instance est prête tout de suite.
      initAsync: false,
      interpolation: { escapeValue: false },
    })
  instance.on("languageChanged", (lng) => {
    if (typeof document !== "undefined") document.documentElement.lang = lng
    if (typeof localStorage !== "undefined") localStorage.setItem(STORAGE_KEY, lng)
  })
  if (typeof document !== "undefined") document.documentElement.lang = locale
  return instance
}
