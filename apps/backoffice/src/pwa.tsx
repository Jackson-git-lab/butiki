import { InstallBanner, OfflineNotice, UpdateNotice } from "@butiki/ui/components/pwa-prompts"
import { useTranslation } from "react-i18next"

/** Installation, mise à jour du service worker et avertissement hors connexion de l'espace commerçant. */
export function PwaShell() {
  const { t } = useTranslation()
  return (
    <>
      <UpdateNotice
        enabled={import.meta.env.PROD}
        labels={{
          message: t("common.pwa.update.message"),
          reload: t("common.pwa.update.reload"),
          dismiss: t("common.pwa.update.dismiss"),
        }}
      />
      <InstallBanner
        labels={{
          region: t("common.pwa.install.region"),
          title: t("common.pwa.install.title"),
          description: t("common.pwa.install.description"),
          install: t("common.pwa.install.action"),
          dismiss: t("common.pwa.install.dismiss"),
          iosTitle: t("common.pwa.install.iosTitle"),
          iosSteps: t("common.pwa.install.iosSteps"),
        }}
      />
    </>
  )
}

/** Bandeau en tête des pages : on peut lire ce qui a déjà été chargé, mais plus rien modifier. */
export function OfflineBanner() {
  const { t } = useTranslation()
  return <OfflineNotice message={t("common.pwa.offline.readOnly")} />
}
