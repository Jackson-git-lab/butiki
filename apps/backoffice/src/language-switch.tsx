import { isLocale, locales } from "@butiki/i18n"
import { ToggleGroup, ToggleGroupItem } from "@butiki/ui/components/ui/toggle-group"
import { useTranslation } from "react-i18next"

/** Choix de la langue de l'espace commerçant, gardé pour les visites suivantes. */
export function LanguageSwitch() {
  const { t, i18n } = useTranslation()
  return (
    <ToggleGroup
      type="single"
      size="sm"
      aria-label={t("common.language.label")}
      value={i18n.language}
      onValueChange={(value) => isLocale(value) && i18n.changeLanguage(value)}
    >
      {locales.map((locale) => (
        <ToggleGroupItem key={locale} value={locale} aria-label={t(`common.language.${locale}`)} className="uppercase">
          {locale}
        </ToggleGroupItem>
      ))}
    </ToggleGroup>
  )
}
