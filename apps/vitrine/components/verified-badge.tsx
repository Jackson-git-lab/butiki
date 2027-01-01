import { useTranslations } from "next-intl"

/** « Identité du vendeur vérifiée » : rendu par le serveur, sans script. */
export function VerifiedBadge() {
  const t = useTranslations("vitrine.shop")
  return (
    <p className="inline-flex items-center gap-1.5 font-medium text-foreground">
      <svg
        aria-hidden
        viewBox="0 0 24 24"
        className="size-4 shrink-0"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
      >
        <path d="M12 3 4 6v6c0 4.5 3.4 7.6 8 9 4.6-1.4 8-4.5 8-9V6l-8-3Z" />
        <path d="m9 12 2 2 4-4" />
      </svg>
      {t("identityVerified")}
    </p>
  )
}
