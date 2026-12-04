import { useEffect, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Alert02Icon, CheckmarkCircle02Icon, Clock01Icon, QrCodeIcon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Spinner } from "../../src/components/ui/spinner"
import { formatFCFA } from "../../src/lib/utils"
import { setProto, useProto, type PlacedOrder } from "../store"
import { optionText, productOf } from "./cart"
import { Steps } from "./checkout"
import { NB, StoreFrame } from "./frame"

export type PayState = "redirection" | "attente" | "carte" | "reussi" | "echoue" | "expire"
const RESERVATION_MS = 15 * 60 * 1000

const go = (etat: PayState) => (window.location.hash = `/boutique/paiement?etat=${etat}`)
const phone = (p: string) => p.replace(/(\d{2})(?=\d)/g, "$1 ")

/** Compte à rebours de la réservation : « 14:32 ». */
function useCountdown(order: PlacedOrder | null) {
  const [now, setNow] = useState(Date.now())
  useEffect(() => {
    const t = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(t)
  }, [])
  const left = order ? Math.max(0, order.reservedAt + RESERVATION_MS - now) : 0
  const m = Math.floor(left / 60000)
  const s = Math.floor((left % 60000) / 1000)
  return { left, text: `${m}:${String(s).padStart(2, "0")}`, minutes: m }
}

/** Panneau de démonstration : dans le vrai produit, c'est Wave ou la banque qui répond. */
function Simulate({ children }: { children: ReactNode }) {
  return (
    <div className="flex flex-col gap-2.5 rounded-2xl border border-dashed border-border p-4">
      <p className="text-xs text-muted-foreground">
        Prototype{NB}: dans la vraie boutique, la réponse vient de {`Wave ou de la banque`}. Choisissez-la pour voir l’écran suivant.
      </p>
      <div className="flex flex-wrap gap-2">{children}</div>
    </div>
  )
}

function Panel({ icon, tone = "neutral", title, children }: { icon?: ReactNode; tone?: "neutral" | "success" | "danger" | "warning"; title: ReactNode; children?: ReactNode }) {
  const ring = { neutral: "bg-muted text-foreground", success: "bg-success-soft text-success", danger: "bg-danger-soft text-danger", warning: "bg-warning-soft text-warning" }[tone]
  return (
    <div className="flex flex-col items-center gap-4 text-center">
      {icon && <div className={`grid size-16 place-items-center rounded-full ${ring}`}>{icon}</div>}
      <h1 className="text-2xl font-semibold tracking-tight text-balance md:text-[1.75rem]">{title}</h1>
      {children}
    </div>
  )
}

function OrderLines({ order }: { order: PlacedOrder }) {
  return (
    <section aria-label="Votre commande" className="flex flex-col gap-3 rounded-2xl bg-card p-5 text-left shadow-card">
      <ul className="flex flex-col gap-3">
        {order.lines.map((l) => {
          const p = productOf(l)
          return (
            <li key={l.key} className="flex items-center gap-3 text-sm">
              <img src={p.images[0]?.src} alt="" width={44} height={44} className="size-11 rounded-lg bg-muted object-cover" />
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">{l.qty} × {p.name}</span>
                {optionText(l) && <span className="block truncate text-muted-foreground">{optionText(l)}</span>}
              </span>
              <span className="tabular">{formatFCFA(p.price * l.qty)}</span>
            </li>
          )
        })}
      </ul>
      <dl className="flex flex-col gap-1.5 border-t border-border/70 pt-3 text-sm">
        <div className="flex justify-between">
          <dt className="text-muted-foreground">Livraison</dt>
          <dd className="tabular">{order.delivery.mode === "retrait" ? "Retrait gratuit" : order.shipping ? formatFCFA(order.shipping) : "Offerte"}</dd>
        </div>
        {order.discount > 0 && (
          <div className="flex justify-between text-success">
            <dt>Code {order.promo}</dt>
            <dd className="tabular">−{formatFCFA(order.discount)}</dd>
          </div>
        )}
        <div className="flex justify-between font-medium">
          <dt>Total</dt>
          <dd className="tabular">{formatFCFA(order.total)}</dd>
        </div>
      </dl>
    </section>
  )
}

export function PaymentPage({ state }: { state: PayState }) {
  const proto = useProto()
  const order = proto.order
  const cd = useCountdown(order)

  // « Ouverture de Wave… » ne dure que le temps d'ouvrir l'application.
  useEffect(() => {
    if (state !== "redirection") return
    const t = window.setTimeout(() => go("attente"), 1800)
    return () => window.clearTimeout(t)
  }, [state])

  // Délai dépassé : la réservation est libérée.
  useEffect(() => {
    if ((state === "attente" || state === "carte") && order && cd.left === 0) go("expire")
  }, [state, order, cd.left])

  // Commande confirmée : le panier est vidé.
  useEffect(() => {
    if (state === "reussi" && proto.cart.length) setProto({ cart: [], promo: null })
  }, [state, proto.cart.length])

  const restart = () => {
    if (order) setProto({ order: { ...order, reservedAt: Date.now() } })
    go(order?.method === "carte" ? "carte" : "redirection")
  }

  let body: ReactNode
  if (!order) {
    body = (
      <Panel title="Aucun paiement en cours">
        <Button asChild className="h-11 rounded-full px-6">
          <a href="#/boutique">Retour à la boutique</a>
        </Button>
      </Panel>
    )
  } else if (state === "redirection") {
    body = (
      <Panel icon={<Spinner className="size-7" />} title={`Ouverture de Wave…`}>
        <p className="max-w-sm text-muted-foreground">Si l’application ne s’ouvre pas, vérifiez qu’elle est installée sur ce téléphone.</p>
      </Panel>
    )
  } else if (state === "attente" || state === "carte") {
    const wave = state === "attente"
    body = (
      <div className="flex flex-col gap-6">
        <Panel icon={<Spinner className="size-7" />} title={wave ? "Confirmez le paiement dans Wave" : "Paiement par carte en cours"}>
          <p className="max-w-sm text-muted-foreground">
            {wave
              ? `Ouvrez Wave et validez le paiement de ${formatFCFA(order.total)} à ${proto.shopName}. Cette page se met à jour toute seule.`
              : `Finissez le paiement de ${formatFCFA(order.total)} sur la page sécurisée de votre banque. Cette page se met à jour toute seule.`}
          </p>
          <p className="inline-flex items-center gap-2 rounded-full bg-card px-4 py-2 text-sm shadow-card">
            <HugeiconsIcon icon={Clock01Icon} strokeWidth={2} className="size-4 text-muted-foreground" />
            <span>
              Articles réservés encore <span className="font-semibold tabular" aria-hidden>{cd.text}</span>
              <span className="sr-only">{cd.minutes + 1} minutes</span>
            </span>
          </p>
        </Panel>

        {wave && (
          // Sur ordinateur, le client paie en scannant le QR code avec son téléphone.
          <div className="mx-auto hidden w-full max-w-xs flex-col items-center gap-3 rounded-2xl bg-card p-5 text-center shadow-card md:flex">
            <div className="grid aspect-square w-40 place-items-center rounded-xl bg-muted text-muted-foreground">
              <HugeiconsIcon icon={QrCodeIcon} strokeWidth={1.4} className="size-12" />
            </div>
            <p className="text-sm">Sur ordinateur{NB}: scannez le QR code avec l’application Wave.</p>
            <p className="text-xs text-muted-foreground">Le vrai QR code s’affichera ici.</p>
          </div>
        )}

        <div className="flex flex-col items-center gap-2">
          {wave && (
            <Button variant="outline" className="h-11 rounded-full px-6" onClick={() => go("redirection")}>Rouvrir Wave</Button>
          )}
          <a href="#/boutique/commande/paiement" className="inline-flex min-h-11 items-center text-sm font-medium text-primary-ink underline-offset-2 hover:underline">
            Payer autrement
          </a>
        </div>

        <Simulate>
          <Button size="sm" variant="outline" onClick={() => go("reussi")}>Paiement accepté</Button>
          <Button size="sm" variant="outline" onClick={() => go("echoue")}>Paiement refusé</Button>
          <Button size="sm" variant="outline" onClick={() => go("expire")}>Délai dépassé</Button>
        </Simulate>
      </div>
    )
  } else if (state === "reussi") {
    const cod = order.method === "livraison"
    body = (
      <div className="flex flex-col gap-6">
        <Panel tone="success" icon={<HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-8" />} title="Commande confirmée">
          <p className="text-muted-foreground">
            Commande n°{NB}<span className="font-medium text-foreground tabular">{order.id}</span>
          </p>
          <p className="max-w-sm text-pretty text-muted-foreground">
            {cod ? `Vous paierez ${formatFCFA(order.total)} à la réception. ` : `Paiement de ${formatFCFA(order.total)} reçu par ${proto.shopName}. `}
            Vous recevrez un SMS au {phone(order.delivery.phone)} avec le lien de suivi.
          </p>
        </Panel>
        <OrderLines order={order} />
        <div className="flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Button asChild size="lg" className="h-12 rounded-full px-6 text-base">
            <a href="#/boutique/suivi/exemple">Suivre ma commande</a>
          </Button>
          <Button asChild size="lg" variant="ghost" className="h-12 rounded-full px-6 text-base">
            <a href="#/boutique">Continuer mes achats</a>
          </Button>
        </div>
      </div>
    )
  } else if (state === "echoue") {
    body = (
      <div className="flex flex-col gap-6">
        <Panel tone="danger" icon={<HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-8" />} title="Le paiement n’a pas abouti">
          <p className="max-w-sm text-pretty text-muted-foreground">
            {order.method === "carte" ? "La banque a refusé le paiement" : "Wave n’a pas confirmé le paiement"}{NB}: solde insuffisant, ou paiement annulé. Aucun montant n’a été prélevé. Votre panier est conservé.
          </p>
        </Panel>
        <div className="flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Button size="lg" className="h-12 rounded-full px-6 text-base" onClick={restart}>
            {order.method === "carte" ? "Réessayer par carte" : "Réessayer avec Wave"}
          </Button>
          <Button asChild size="lg" variant="outline" className="h-12 rounded-full px-6 text-base">
            <a href="#/boutique/commande/paiement">Payer autrement</a>
          </Button>
        </div>
      </div>
    )
  } else {
    body = (
      <div className="flex flex-col gap-6">
        <Panel tone="warning" icon={<HugeiconsIcon icon={Clock01Icon} strokeWidth={2} className="size-8" />} title="Le délai de paiement est dépassé">
          <p className="max-w-sm text-pretty text-muted-foreground">
            Vos articles ne sont plus réservés, mais ils sont toujours disponibles. Aucun montant n’a été prélevé. Voulez-vous recommencer{" "}?
          </p>
        </Panel>
        <div className="flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Button size="lg" className="h-12 rounded-full px-6 text-base" onClick={restart}>Recommencer le paiement</Button>
          <Button asChild size="lg" variant="outline" className="h-12 rounded-full px-6 text-base">
            <a href="#/boutique/panier">Revoir mon panier</a>
          </Button>
        </div>
      </div>
    )
  }

  return (
    <StoreFrame minimal={state !== "reussi"}>
      <div className="mx-auto flex w-full max-w-xl flex-col gap-8 px-4 pt-6 pb-16 md:pt-10">
        <div className="flex justify-center">
          <Steps current={3} />
        </div>
        <div aria-live="polite">{body}</div>
      </div>
    </StoreFrame>
  )
}
