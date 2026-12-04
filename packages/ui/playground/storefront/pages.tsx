import { HugeiconsIcon } from "@hugeicons/react"
import { CallIcon, Tick02Icon, Location01Icon, Store01Icon, WhatsappIcon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { cn, formatFCFA } from "../../src/lib/utils"
import { shopExample } from "../data"
import { useProto } from "../store"
import { optionText, productOf } from "./cart"
import { NB, StoreFrame, StoreTitle } from "./frame"
import { intlPhone, telHref, waHref } from "../../src/lib/countries"

/* Coordonnées d'exemple de la boutique (réglées par le commerçant dans « Boutique »). */
const shopPhone = () => shopExample.phone
const shopAddress = () => shopExample.address

/* --------------------------------- Suivi --------------------------------- */

const STEPS = [
  { title: "Commande reçue", when: "Aujourd’hui, 15:02" },
  { title: "Paiement confirmé", when: "Aujourd’hui, 15:03" },
  { title: "En préparation", when: "Aujourd’hui, 16:20" },
  { title: "Expédiée", when: null },
  { title: "Livrée", when: null },
]

/** Suivi de commande, ouvert depuis le lien reçu par SMS ou WhatsApp, sans compte. */
export function TrackingPage() {
  const proto = useProto()
  const order = proto.order
  const cod = order?.method === "livraison"
  // Exemple : la commande est en préparation. Paiement à la livraison : pas d'étape « Paiement confirmé ».
  const steps = cod ? STEPS.filter((s) => s.title !== "Paiement confirmé") : STEPS
  const current = cod ? 1 : 2

  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-xl flex-col gap-6 px-4 pt-5 pb-16 md:pt-10">
        <div className="flex flex-col gap-1">
          <StoreTitle>Suivi de commande</StoreTitle>
          <p className="text-muted-foreground">
            Commande n°{NB}<span className="tabular">{order?.id ?? "1049"}</span>
            {order && <>, {formatFCFA(order.total)}{cod ? " à payer à la livraison" : ""}</>}
          </p>
        </div>

        <section aria-label="Étapes" className="rounded-2xl bg-card p-5 shadow-card">
          <ol className="flex flex-col">
            {steps.map((s, i) => {
              const done = i < current
              const now = i === current
              return (
                <li key={s.title} aria-current={now ? "step" : undefined} className="relative flex gap-4 pb-6 last:pb-0">
                  {i < steps.length - 1 && <span aria-hidden className={cn("absolute top-6 left-[11px] h-[calc(100%-1.5rem)] w-0.5", done ? "bg-primary" : "bg-border")} />}
                  <span
                    className={cn(
                      "relative grid size-6 shrink-0 place-items-center rounded-full",
                      done ? "bg-primary text-primary-foreground" : now ? "bg-card shadow-[inset_0_0_0_2px_var(--primary)]" : "bg-card shadow-[inset_0_0_0_2px_var(--border)]",
                    )}
                  >
                    {done && <HugeiconsIcon icon={Tick02Icon} strokeWidth={2.6} className="size-3.5" />}
                    {now && <span className="size-2 rounded-full bg-primary" />}
                  </span>
                  <div className="-mt-0.5 flex flex-col">
                    <span className={cn("font-medium", !done && !now && "text-muted-foreground")}>
                      {s.title}
                      {done && <span className="sr-only"> (terminé)</span>}
                      {now && <span className="sr-only"> (étape en cours)</span>}
                    </span>
                    {s.when && <span className="text-sm text-muted-foreground">{s.when}</span>}
                    {now && <span className="text-sm text-muted-foreground">La boutique vous appellera avant la livraison.</span>}
                  </div>
                </li>
              )
            })}
          </ol>
        </section>

        {order && (
          <section aria-labelledby="tr-items" className="flex flex-col gap-3 rounded-2xl bg-card p-5 shadow-card">
            <h2 id="tr-items" className="font-semibold">Articles</h2>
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
                  </li>
                )
              })}
            </ul>
            <div className="flex items-start gap-2 border-t border-border/70 pt-3 text-sm">
              <HugeiconsIcon icon={order.delivery.mode === "livraison" ? Location01Icon : Store01Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
              <span>
                {order.delivery.mode === "livraison" ? `${order.delivery.area}, ${order.delivery.city}` : `Retrait à la boutique, ${shopAddress()}`}
              </span>
            </div>
          </section>
        )}

        <ContactButtons />
      </div>
    </StoreFrame>
  )
}

function ContactButtons() {
  return (
    <div className="flex flex-col gap-2 sm:flex-row">
      <Button asChild variant="outline" size="lg" className="h-12 rounded-full sm:flex-1">
        <a href={telHref(shopPhone())}>
          <HugeiconsIcon icon={CallIcon} strokeWidth={2} />
          Appeler la boutique
        </a>
      </Button>
      <Button asChild variant="outline" size="lg" className="h-12 rounded-full sm:flex-1">
        <a href={waHref(shopPhone())} target="_blank" rel="noreferrer">
          <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
          Écrire sur WhatsApp
        </a>
      </Button>
    </div>
  )
}

/* ----------------------------- Bientôt disponible ----------------------------- */

/** Ce que voit un client tant que la boutique n'est pas publiée (essai en cours). */
export function ComingSoonPage() {
  const proto = useProto()
  return (
    <StoreFrame minimal>
      <div className="mx-auto flex min-h-[60svh] max-w-md flex-col items-center justify-center gap-3 px-6 py-16 text-center">
        <span className="grid size-16 place-items-center rounded-2xl bg-card text-2xl font-semibold text-primary-ink shadow-card">
          {proto.shopName.trim().charAt(0).toUpperCase()}
        </span>
        <h1 className="text-[2rem] leading-tight font-semibold tracking-tight text-balance">{proto.shopName} ouvre bientôt</h1>
        <p className="text-pretty text-muted-foreground">La boutique se prépare. Revenez dans quelques jours, ou contactez-la directement.</p>
        <div className="mt-4 w-full">
          <ContactButtons />
        </div>
      </div>
    </StoreFrame>
  )
}

/* ------------------------------ À propos, contact ------------------------------ */

export function AboutPage() {
  const proto = useProto()
  return (
    <StoreFrame>
      <article className="mx-auto flex w-full max-w-xl flex-col gap-4 px-4 pt-5 pb-16 md:pt-10">
        <StoreTitle back={{ href: "#/boutique", label: "Retour à la boutique" }}>À propos</StoreTitle>
        <p className="text-lg leading-relaxed text-pretty">
          {proto.shopName} fabrique à Abidjan des sacs, bijoux et accessoires en pagne, cousus à la main en petites séries.
        </p>
        <p className="leading-relaxed text-pretty text-muted-foreground">
          Texte d’exemple. Le commerçant écrit cette page dans «{NB}Boutique{NB}», avec ses propres mots et ses photos.
        </p>
      </article>
    </StoreFrame>
  )
}

export function ContactPage() {
  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-xl flex-col gap-5 px-4 pt-5 pb-16 md:pt-10">
        <StoreTitle back={{ href: "#/boutique", label: "Retour à la boutique" }}>Contact</StoreTitle>
        <dl className="overflow-hidden rounded-2xl bg-card shadow-card">
          {[
            ["Téléphone", intlPhone(shopPhone())],
            ["Adresse", shopAddress()],
            ["Horaires", shopExample.hours],
          ].map(([k, v]) => (
            <div key={k} className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)] gap-3 border-b border-border/70 px-4 py-3.5 text-sm last:border-0">
              <dt className="text-muted-foreground">{k}</dt>
              <dd className="tabular">{v}</dd>
            </div>
          ))}
        </dl>
        <ContactButtons />
      </div>
    </StoreFrame>
  )
}

/** Livraison et retours : conditions écrites par le commerçant (exemple). */
export function PolicyPage() {
  const proto = useProto()
  const sections: Array<[string, string[]]> = [
    [
      "Livraison",
      [
        ...proto.zones.map((z) => `${z.name} (${z.areas.join(", ")})${NB}: ${formatFCFA(z.fee)}, sous ${z.delay}.`),
        ...(Number.isFinite(proto.freeFrom) ? [`Offerte dès ${formatFCFA(proto.freeFrom)} d’achats.`] : []),
        "Le livreur vous appelle avant de passer. Gardez votre téléphone à portée de main.",
      ],
    ],
    ...(proto.pickup ? [["Retrait à la boutique", [`Gratuit, ${shopExample.address}.`, shopExample.hours + "."]] as [string, string[]]] : []),
    [
      "Échanges et retours",
      [
        `Échange possible sous 7${NB}jours si la taille ne convient pas, article non porté et avec son étiquette.`,
        "Contactez-nous avant de revenir à la boutique, nous préparons l’échange.",
        "Les produits de beauté ouverts ne sont ni repris ni échangés.",
      ],
    ],
  ]
  return (
    <StoreFrame>
      <article className="mx-auto flex w-full max-w-xl flex-col gap-6 px-4 pt-5 pb-16 md:pt-10">
        <StoreTitle back={{ href: "#/boutique", label: "Retour à la boutique" }}>Livraison et retours</StoreTitle>
        <p className="text-sm text-muted-foreground">Conditions d’exemple. Le commerçant les écrit dans «{NB}Boutique{NB}».</p>
        {sections.map(([t, items]) => (
          <section key={t} className="flex flex-col gap-2">
            <h2 className="text-lg font-semibold">{t}</h2>
            <ul className="flex list-disc flex-col gap-1.5 pl-5 leading-relaxed text-foreground/85">
              {items.map((i) => <li key={i}>{i}</li>)}
            </ul>
          </section>
        ))}
        <ContactButtons />
      </article>
    </StoreFrame>
  )
}
