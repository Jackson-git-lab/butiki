"use client"

import { useTranslations } from "next-intl"
import { useEffect, useRef, useState, type ReactNode } from "react"
import { sendCode, signOut, verifyCode, verifyFactor } from "../app/boutique/[slug]/(shop)/mes-donnees/actions"
import { MyAccount } from "./my-account"
import { Button } from "./my-controls"
import { MyFactor } from "./my-factor"
import { SignIn } from "./sign-in"

type Step = "identify" | "factor" | "account"
type Props = {
  initialStep: Step
  /** Faux tant qu'aucun fournisseur de SMS n'est branché. */
  phoneOpen: boolean
  country: string
  shopPhone: string | null
  privacyUrl: string
}

/** Connexion par code reçu, puis les actions sur le compte. */
export function MyData({ initialStep, phoneOpen, country, shopPhone, privacyUrl }: Props) {
  const t = useTranslations("vitrine.myData")
  const factor = useTranslations("common.secondFactor")
  const [step, setStep] = useState<Step>(initialStep)
  const [notice, setNotice] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  // Vrai après un premier changement d'étape : chaque nouvelle étape reçoit alors le focus.
  const [moved, setMoved] = useState(false)
  const heading = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    if (moved) heading.current?.focus()
  }, [step, moved])

  function go(next: Step, message: string | null = null) {
    setMoved(true)
    setNotice(message)
    setStep(next)
  }

  async function leave(message: string | null = null) {
    setBusy(true)
    try {
      await signOut()
      go("identify", message)
    } catch {
      // Réseau coupé : la session reste affichée, le bouton redevient actif.
    } finally {
      setBusy(false)
    }
  }

  const title = (text: string) => (
    <h2 ref={heading} tabIndex={-1} className="text-xl font-semibold tracking-tight outline-none">
      {text}
    </h2>
  )

  let content: ReactNode
  if (step === "account") {
    content = (
      <>
        {title(t("accountTitle"))}
        <MyAccount onSignedOut={leave} privacyUrl={privacyUrl} />
        <Button variant="outline" className="self-start" disabled={busy} onClick={() => void leave()}>
          {t("signOut")}
        </Button>
      </>
    )
  } else if (step === "factor") {
    content = (
      <>
        {title(t("factorTitle"))}
        <MyFactor verify={verifyFactor} onVerified={() => go("account")} />
        <Button variant="outline" className="self-start" disabled={busy} onClick={() => void leave()}>
          {factor("signOut")}
        </Button>
      </>
    )
  } else {
    content = (
      <SignIn
        sendCode={sendCode}
        verifyCode={verifyCode}
        phoneOpen={phoneOpen}
        country={country}
        shopPhone={shopPhone}
        privacyUrl={privacyUrl}
        notice={notice}
        // Après une déconnexion, le titre reprend le focus ; pas à l'arrivée sur la page.
        focusOnMount={moved}
        onSignedIn={(pending) => go(pending ? "factor" : "account")}
      />
    )
  }

  return <div className="flex flex-col gap-4">{content}</div>
}
