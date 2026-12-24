import { Logo } from "@butiki/ui/components/logo"
import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { useEffect, useRef, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { failureMessage } from "./messages"
import { useSignOut } from "./session"

export const CONTROL =
  "min-h-11 w-full min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

/** Mise en page des écrans hors console : logo et carte centrée. */
export function AuthScreen({ title, children }: { title: string; children: ReactNode }) {
  const heading = useRef<HTMLHeadingElement>(null)
  // Le titre reçoit le focus : un lecteur d'écran annonce le changement d'écran.
  useEffect(() => heading.current?.focus(), [title])
  return (
    <div className="flex min-h-svh flex-col items-center gap-8 bg-background px-4 py-10 text-foreground">
      <Logo className="h-7" />
      <main className="flex w-full max-w-md min-w-0 flex-col gap-4 rounded-xl border bg-card p-6 break-words">
        <h1 ref={heading} tabIndex={-1} className="text-2xl font-semibold tracking-tight outline-none">
          {title}
        </h1>
        {children}
      </main>
    </div>
  )
}

export function Failure({ error }: { error: unknown }) {
  const { t } = useTranslation()
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{failureMessage(error, t)}</AlertDescription>
    </Alert>
  )
}

export function SignOutButton({ label }: { label?: string }) {
  const { t } = useTranslation()
  const leaving = useSignOut()
  return (
    <>
      <Button variant="outline" className="min-h-11" disabled={leaving.isPending} onClick={() => leaving.mutate()}>
        {label ?? t("admin.auth.signOut")}
      </Button>
      {leaving.isError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{t("admin.auth.errors.signOut")}</AlertDescription>
        </Alert>
      )}
    </>
  )
}
