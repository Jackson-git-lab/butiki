import { Logo } from "@butiki/ui/components/logo"
import { useEffect, useRef, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { SITE_URL } from "../api"

/** Mise en page centrée des pages de compte : logo, carte, lien du bas. */
export function AuthLayout({
  title,
  desc,
  children,
  foot,
}: {
  title: string
  desc?: ReactNode
  children: ReactNode
  foot?: ReactNode
}) {
  const { t } = useTranslation()
  const ref = useRef<HTMLHeadingElement>(null)
  // Le titre reçoit le focus : un lecteur d'écran annonce la page.
  useEffect(() => ref.current?.focus(), [title])
  return (
    <div className="relative flex min-h-svh flex-col items-center overflow-hidden bg-background px-4 py-10 md:justify-center">
      <div
        aria-hidden
        className="pointer-events-none absolute inset-x-0 top-0 h-[520px] bg-[radial-gradient(55%_60%_at_50%_0%,color-mix(in_oklab,var(--primary)_16%,transparent),transparent_70%)]"
      />
      <header className="relative mb-8">
        <a
          href={SITE_URL}
          className="inline-flex rounded-md focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-ring"
          aria-label={t("backoffice.auth.backToSite")}
        >
          <Logo className="h-7" />
        </a>
      </header>
      <main className="relative w-full max-w-[420px] rounded-[1.75rem] bg-card p-6 shadow-pop md:p-9">
        <div className="mb-6 flex flex-col gap-1.5">
          <h1
            ref={ref}
            tabIndex={-1}
            className="font-display text-[26px] leading-tight font-semibold tracking-[-0.02em] outline-none"
          >
            {title}
          </h1>
          {desc && <p className="text-[15px] text-muted-foreground">{desc}</p>}
        </div>
        {children}
      </main>
      {foot && (
        <footer className="relative mt-6 max-w-[420px] text-center text-sm text-muted-foreground">
          <p>{foot}</p>
        </footer>
      )}
    </div>
  )
}

export function Consent() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.auth.consent" })
  return (
    <p className="mt-5 text-xs leading-relaxed text-muted-foreground">
      {t("before")}{" "}
      <a href={`${SITE_URL}/cgu`} className="underline underline-offset-2">
        {t("terms")}
      </a>{" "}
      {t("and")}{" "}
      <a href={`${SITE_URL}/confidentialite`} className="underline underline-offset-2">
        {t("privacy")}
      </a>
      {t("after")}
    </p>
  )
}
