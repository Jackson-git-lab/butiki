import "./site.css"
import { useMemo, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  ArrowDown01Icon,
  ArrowRight01Icon,
  Cancel01Icon,
  CheckmarkCircle02Icon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  InformationCircleIcon,
  PackageIcon,
  Rocket01Icon,
  Search01Icon,
  ShieldKeyIcon,
  Invoice01Icon,
  WhatsappIcon,
} from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { cn, formatFCFA } from "../../src/lib/utils"
import { PLANS, TRIAL_DAYS } from "../data"
import { Header, SiteFooter } from "./landing"

const NB = " "
const NNB = " "
const focusRing = "focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"

export function SitePage({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-svh flex-col overflow-x-clip bg-background">
      <Header />
      <main id="contenu" tabIndex={-1} className="flex-1 outline-none">{children}</main>
      <SiteFooter />
    </div>
  )
}

function Faq({ items }: { items: Array<[string, ReactNode]> }) {
  return (
    <div className="flex flex-col border-t border-border/70">
      {items.map(([q, a]) => (
        <details key={q} className="group border-b border-border/70">
          <summary className={cn("flex min-h-16 cursor-pointer list-none items-center gap-4 py-3 text-lg font-medium [&::-webkit-details-marker]:hidden", focusRing)}>
            <span className="flex-1">{q}</span>
            <HugeiconsIcon icon={ArrowDown01Icon} strokeWidth={2} className="size-5 shrink-0 text-muted-foreground transition-transform duration-200 group-open:rotate-180" />
          </summary>
          <div className="pb-5 text-pretty text-muted-foreground">{a}</div>
        </details>
      ))}
    </div>
  )
}

/* ================================= Tarifs ================================= */

type Cell = boolean | string
const COMPARE: Array<{ group: string; rows: Array<[string, Cell, Cell, Cell]> }> = [
  {
    group: "Boutique",
    rows: [
      ["Boutiques", "1", "1", "1"],
      ["Produits", "200", "Illimités", "Illimités"],
      ["Adresse exemple.butiki.ci", true, true, true],
      ["Votre propre nom de domaine", false, true, true],
      ["3 modèles, couleur et logo", true, true, true],
    ],
  },
  {
    group: "Ventes",
    rows: [
      ["Wave, carte Visa, paiement à la livraison", true, true, true],
      ["Commission de Butiki sur les ventes", "Aucune", "Aucune", "Aucune"],
      ["Codes promo", true, true, true],
      ["Plusieurs points de retrait", false, false, true],
    ],
  },
  {
    group: "Gestion",
    rows: [
      ["Statistiques", "De base", "Détaillées", "Détaillées"],
      ["Import de produits par fichier", false, true, true],
      ["Notifications WhatsApp", false, true, true],
      ["Employés", false, "3", "10"],
      ["Export comptable", false, false, true],
      ["Assistance", "Par WhatsApp", "Par WhatsApp", "Prioritaire"],
    ],
  },
]

function CellView({ v }: { v: Cell }) {
  if (v === true)
    return (
      <span className="inline-flex text-primary-ink">
        <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5" />
        <span className="sr-only">Inclus</span>
      </span>
    )
  if (v === false)
    return (
      <span className="inline-flex text-muted-foreground/70">
        <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-4" />
        <span className="sr-only">Non inclus</span>
      </span>
    )
  return <span className="text-sm">{v}</span>
}

const BILLING: Array<[string, ReactNode]> = [
  [`Comment payer mon abonnement${NNB}?`, "Par Wave ou par carte Visa, depuis « Offre et facturation ». Le paiement est mensuel. Vous recevez une facture par e-mail et dans votre espace."],
  [`L’essai est-il vraiment gratuit${NNB}?`, `Oui. Pendant ${TRIAL_DAYS}${NB}jours, vous préparez votre boutique sans payer et sans donner de moyen de paiement. Vous payez le premier mois seulement au moment de la mettre en ligne.`],
  [`Que se passe-t-il si je ne paie pas un mois${NNB}?`, "Vous êtes prévenu par SMS 3 jours avant l’échéance. Sans paiement, la boutique est mise en pause\u00a0: elle affiche « Ouvre bientôt », mais rien n’est supprimé. Elle revient dès le paiement."],
  [`Puis-je changer d’offre${NNB}?`, "À tout moment. Si vous montez en gamme, la différence est calculée au prorata des jours restants. Si vous descendez, le changement s’applique au mois suivant."],
  [`Y a-t-il des frais en plus${NNB}?`, "Pas de la part de Butiki. Wave et le prestataire carte prélèvent leurs propres frais sur chaque paiement de vos clients, selon votre contrat avec eux. Le nom de domaine personnalisé (offres Pro et Business) s’achète à part chez un bureau d’enregistrement."],
  [`Puis-je arrêter quand je veux${NNB}?`, "Oui, sans engagement. Vous pouvez exporter vos produits et vos commandes avant de partir."],
]

export function PricingPage() {
  // Sur mobile, une seule offre à la fois face aux libellés : le tableau reste lisible sans défiler de côté.
  const [mobilePlan, setMobilePlan] = useState(1)
  const hide = (i: number) => (i === mobilePlan ? "" : "hidden md:table-cell")
  return (
    <SitePage>
      <section aria-labelledby="pricing-title" className="mx-auto flex max-w-6xl flex-col gap-10 px-4 pt-12 pb-16 md:px-8 md:pt-20">
        <div className="flex max-w-2xl flex-col gap-4">
          <h1 id="pricing-title" className="hero-title text-[2.75rem] leading-[1] font-semibold tracking-[-0.045em] text-balance md:text-[4.5rem]">
            Un prix fixe, sans commission sur vos ventes
          </h1>
          <p className="text-lg text-pretty text-muted-foreground">
            {TRIAL_DAYS}{NB}jours pour préparer votre boutique sans payer. Vous choisissez une offre au moment de la mettre en ligne, et vous en changez quand vous voulez.
          </p>
        </div>
        <ul className="grid gap-5 md:grid-cols-3">
          {PLANS.map((p) => (
            <li key={p.id} className="flex flex-col gap-5 rounded-3xl bg-card p-6 shadow-card md:p-7">
              <div className="flex flex-col gap-1">
                <h2 className="text-xl font-semibold">{p.name}</h2>
                <p className="text-muted-foreground">{p.summary}</p>
              </div>
              <p className="flex flex-col">
                <span className="flex items-baseline gap-1.5">
                  <span className="text-4xl font-semibold tracking-tight tabular">{formatFCFA(p.price)}</span>
                  <span className="text-muted-foreground">par mois</span>
                </span>
                {p.indicative && <span className="text-xs text-muted-foreground">Prix indicatif, confirmé au lancement.</span>}
              </p>
              <Button asChild size="lg" variant="outline" className="mt-auto h-12 rounded-full bg-card text-base">
                <a href="#/bienvenue">Commencer l’essai</a>
              </Button>
            </li>
          ))}
        </ul>
      </section>

      <section aria-labelledby="compare" className="border-y border-border/60 bg-card">
        <div className="mx-auto flex max-w-6xl flex-col gap-8 px-4 py-16 md:px-8">
          <h2 id="compare" className="text-[2rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[2.75rem]">Comparer les offres</h2>
          <div role="group" aria-label="Offre affichée" className="flex rounded-full bg-muted p-1 md:hidden">
            {PLANS.map((p, i) => (
              <button
                key={p.id}
                type="button"
                aria-pressed={mobilePlan === i}
                onClick={() => setMobilePlan(i)}
                className={cn("h-10 flex-1 rounded-full text-sm font-medium transition-colors", focusRing, mobilePlan === i ? "bg-card shadow-card" : "text-muted-foreground")}
              >
                {p.name}
              </button>
            ))}
          </div>
          <div className="relative">
            <table className="w-full text-left">
              <caption className="sr-only">Contenu de chaque offre</caption>
              <thead>
                <tr className="border-b border-border">
                  <th scope="col" className="w-[55%] py-3 pr-4 md:w-[40%] text-sm font-normal text-muted-foreground"><span className="sr-only">Fonction</span></th>
                  {PLANS.map((p, i) => (
                    <th key={p.id} scope="col" className={cn("px-2 py-3 text-center", hide(i))}>
                      <span className="block font-semibold">{p.name}</span>
                      <span className="block text-sm font-normal text-muted-foreground tabular">{formatFCFA(p.price)}</span>
                    </th>
                  ))}
                </tr>
              </thead>
              {COMPARE.map((g) => (
                <tbody key={g.group}>
                  <tr>
                    <th colSpan={4} scope="colgroup" className="pt-7 pb-2 text-sm font-semibold">{g.group}</th>
                  </tr>
                  {g.rows.map(([label, ...vals]) => (
                    <tr key={label} className="border-b border-border/60">
                      <th scope="row" className="py-3 pr-4 text-sm font-normal">{label}</th>
                      {vals.map((v, i) => (
                        <td key={i} className={cn("px-2 py-3 text-center", hide(i))}><CellView v={v} /></td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              ))}
            </table>
          </div>
        </div>
      </section>

      <section aria-labelledby="billing" className="mx-auto max-w-3xl px-4 py-16 md:px-8 md:py-24">
        <h2 id="billing" className="mb-8 text-[2rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[2.75rem]">Facturation</h2>
        <Faq items={BILLING} />
      </section>
    </SitePage>
  )
}

/* ============================== Centre d'aide ============================== */

interface Article {
  slug: string
  cat: string
  title: string
  summary: string
  body: Array<{ h?: string; p?: string; steps?: string[]; note?: string }>
}

const CATS = [
  { id: "demarrer", label: "Démarrer", icon: Rocket01Icon },
  { id: "produits", label: "Produits", icon: PackageIcon },
  { id: "commandes", label: "Commandes et livraison", icon: DeliveryTruck01Icon },
  { id: "paiements", label: "Paiements et Wave", icon: CreditCardIcon },
  { id: "abonnement", label: "Abonnement et factures", icon: Invoice01Icon },
  { id: "securite", label: "Compte et sécurité", icon: ShieldKeyIcon },
] as const

const ARTICLES: Article[] = [
  {
    slug: "creer-sa-boutique",
    cat: "demarrer",
    title: "Créer sa boutique en 10 minutes",
    summary: "Les 8 étapes de la création, du numéro de téléphone au premier produit.",
    body: [
      { p: "Il vous faut seulement votre téléphone et une photo de votre premier produit." },
      {
        steps: [
          "Saisissez votre numéro de téléphone, puis le code reçu par SMS.",
          "Choisissez le nom de la boutique : son adresse en ligne est proposée et vérifiée tout de suite.",
          "Choisissez une catégorie et un modèle. Vous pourrez en changer plus tard dans « Apparence ».",
          "Ajoutez votre logo et une couleur (facultatif).",
          "Ajoutez votre premier produit : une photo, un nom, un prix.",
          "Choisissez vos moyens de paiement. Le paiement à la livraison suffit pour commencer.",
        ],
      },
      { note: `Votre boutique reste en préparation pendant l’essai de ${TRIAL_DAYS}${NB}jours. Vos clients voient « Ouvre bientôt » jusqu’à ce que vous la publiiez.` },
    ],
  },
  {
    slug: "publier-sa-boutique",
    cat: "demarrer",
    title: "Publier sa boutique",
    summary: "Ouvrir la boutique à vos clients en choisissant une offre.",
    body: [
      { steps: ["Ouvrez « Offre et facturation ».", "Choisissez une offre.", "Payez le premier mois par Wave ou par carte.", "La boutique est en ligne dès la confirmation du paiement."] },
      { p: "Pour la mettre en pause plus tard, ouvrez « Apparence », puis « Dépublier ». Rien n’est supprimé." },
    ],
  },
  {
    slug: "bonnes-photos",
    cat: "produits",
    title: "Prendre de bonnes photos avec son téléphone",
    summary: "Lumière, fond, angles : ce qui fait vendre.",
    body: [
      { steps: ["Photographiez près d’une fenêtre, en journée, sans flash.", "Posez le produit sur un fond uni et clair.", "Prenez au moins trois photos : de face, de près sur la matière, et porté ou en situation.", "Mettez la plus belle en premier : c’est la photo principale."] },
      { p: "Butiki réduit automatiquement le poids des photos pour que la boutique s’ouvre vite, même en 3G. Vous pouvez ajouter jusqu’à 8 photos par produit." },
    ],
  },
  {
    slug: "tailles-et-coloris",
    cat: "produits",
    title: "Ajouter des tailles et des coloris",
    summary: "Les options et les variantes, avec un stock pour chacune.",
    body: [
      { steps: ["Dans la fiche du produit, activez « Options ».", "Nommez l’option (Taille, Coloris…) et saisissez ses valeurs.", "Le tableau des variantes se crée tout seul : indiquez le stock de chacune, et un prix si elle coûte plus cher."] },
      { note: "Trois options au plus par produit, par exemple Taille, Coloris et Matière." },
    ],
  },
  {
    slug: "traiter-une-commande",
    cat: "commandes",
    title: "Traiter une commande",
    summary: "De « À préparer » à « Livrée », et ce que reçoit le client.",
    body: [
      { p: "Chaque nouvelle commande vous est signalée par SMS. Dans la fiche de la commande, un seul bouton propose l’étape suivante." },
      { steps: ["« À préparer » : le client a payé, ou paiera à la livraison.", "« Expédiée » : le colis est parti. Le client reçoit un SMS.", "« Livrée » : la commande est terminée."] },
      { p: "Pour une vente prise sur WhatsApp ou par téléphone, utilisez « Créer une commande » : le stock et le suivi du client fonctionnent pareil." },
    ],
  },
  {
    slug: "zones-de-livraison",
    cat: "commandes",
    title: "Définir ses zones et frais de livraison",
    summary: "Un prix par groupe de communes, la livraison offerte et le retrait.",
    body: [
      { steps: ["Ouvrez « Livraison ».", "Ajoutez une zone : un nom, les communes ou quartiers, un prix et un délai.", "Indiquez à partir de quel montant la livraison est offerte (facultatif).", "Activez le retrait à la boutique si vos clients peuvent passer."] },
      { note: "Un client dont la commune n’est dans aucune zone peut choisir le retrait ou vous contacter." },
    ],
  },
  {
    slug: "connecter-wave",
    cat: "paiements",
    title: "Connecter son compte Wave Business",
    summary: "Pour recevoir les paiements Wave directement sur votre compte.",
    body: [
      { p: "Il faut un compte Wave Business à votre nom. Wave demande en général une pièce d’identité et un registre du commerce." },
      { steps: ["Dans le portail Wave Business, créez une clé d’accès avec le droit de recevoir des paiements.", "Dans Butiki, ouvrez « Paiements », puis « Connecter » sur la ligne Wave.", "Collez la clé et le secret de signature. Ils sont enregistrés chiffrés et ne sont plus jamais affichés."] },
      { note: "L’argent de vos clients va directement sur votre compte Wave. Butiki ne le reçoit pas et ne prend aucune commission." },
    ],
  },
  {
    slug: "paiement-echoue",
    cat: "paiements",
    title: "Un client dit avoir payé, mais la commande est en attente",
    summary: "Que faire quand le paiement Wave n’est pas confirmé.",
    body: [
      { steps: ["Attendez quelques minutes : Butiki revérifie automatiquement le statut auprès de Wave.", "Demandez au client la référence de la transaction dans son application Wave.", "Comparez-la avec l’historique de votre compte Wave Business.", "Si le paiement apparaît chez Wave mais pas dans Butiki, écrivez à l’assistance avec le numéro de commande."] },
      { note: "Ne marquez jamais une commande comme payée sans voir l’argent sur votre compte." },
    ],
  },
  {
    slug: "changer-offre",
    cat: "abonnement",
    title: "Changer d’offre ou télécharger une facture",
    summary: "Tout se passe dans « Offre et facturation ».",
    body: [
      { p: "La montée en gamme est immédiate, avec un prorata. La descente s’applique au mois suivant. Les factures sont disponibles dès chaque paiement et envoyées à l’adresse e-mail indiquée dans « Paramètres »." },
    ],
  },
  {
    slug: "securite-compte",
    cat: "securite",
    title: "Sécuriser son compte",
    summary: "Code SMS, employés, et ce que Butiki ne vous demandera jamais.",
    body: [
      { p: "Vous vous connectez avec votre numéro et un code à usage unique. Ne communiquez ce code à personne." },
      { note: "Butiki ne vous demandera jamais votre code SMS, ni votre code secret Wave, ni par téléphone, ni par WhatsApp." },
      { p: "Si un employé quitte l’équipe, retirez-le dans « Paramètres » : son accès est coupé immédiatement." },
    ],
  },
]

export const helpTitle = (slug: string) => ARTICLES.find((a) => a.slug === slug)?.title

export function HelpCenterPage() {
  const [q, setQ] = useState("")
  const term = q.trim().toLowerCase()
  const results = useMemo(() => (term ? ARTICLES.filter((a) => `${a.title} ${a.summary}`.toLowerCase().includes(term)) : []), [term])
  return (
    <SitePage>
      <section aria-labelledby="help-title" className="border-b border-border/60 bg-card">
        <div className="mx-auto flex max-w-3xl flex-col gap-5 px-4 py-12 md:py-16">
          <h1 id="help-title" className="hero-title text-[2.75rem] leading-[1] font-semibold tracking-[-0.045em] md:text-[4rem]">Centre d’aide</h1>
          <div className="relative">
            <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="pointer-events-none absolute top-1/2 left-4 size-5 -translate-y-1/2 text-muted-foreground" />
            <input
              type="search"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Wave, livraison, photos…"
              aria-label="Rechercher dans l’aide"
              className="h-13 w-full rounded-full bg-background pr-4 pl-12 text-base shadow-[inset_0_0_0_1px_var(--border)] outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50"
            />
          </div>
          {term && (
            <div aria-live="polite" className="flex flex-col gap-1">
              <p className="text-sm text-muted-foreground">{results.length ? `${results.length} article${results.length > 1 ? "s" : ""}` : `Aucun article pour «${NB}${q.trim()}${NB}». Écrivez-nous, nous répondons dans la journée.`}</p>
              <ArticleList items={results} />
            </div>
          )}
        </div>
      </section>

      <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-12 md:px-8 md:py-16">
        <ul className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
          {CATS.map((c) => {
            const items = ARTICLES.filter((a) => a.cat === c.id)
            return (
              <li key={c.id} className="flex flex-col gap-3 rounded-3xl bg-card p-6 shadow-card">
                <span className="flex items-center gap-3">
                  <span className="grid size-10 place-items-center rounded-xl bg-muted">
                    <HugeiconsIcon icon={c.icon} strokeWidth={1.8} className="size-5" />
                  </span>
                  <h2 className="text-lg font-semibold">{c.label}</h2>
                </span>
                <ArticleList items={items} compact />
              </li>
            )
          })}
        </ul>
        <ContactBlock />
      </div>
    </SitePage>
  )
}

function ArticleList({ items, compact }: { items: Article[]; compact?: boolean }) {
  return (
    <ul className="flex flex-col">
      {items.map((a) => (
        <li key={a.slug}>
          <a href={`#/site/aide/${a.slug}`} className={cn("group flex items-center gap-3 rounded-lg py-2.5 hover:text-primary-ink", focusRing)}>
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="font-medium">{a.title}</span>
              {!compact && <span className="text-sm text-muted-foreground">{a.summary}</span>}
            </span>
            <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 shrink-0 text-muted-foreground" />
          </a>
        </li>
      ))}
    </ul>
  )
}

function ContactBlock() {
  return (
    <section aria-labelledby="contact-support" className="flex flex-col items-start gap-3 rounded-3xl bg-muted px-6 py-8 md:flex-row md:items-center md:justify-between md:px-10">
      <div className="flex flex-col gap-1">
        <h2 id="contact-support" className="text-xl font-semibold">Vous ne trouvez pas la réponse{NNB}?</h2>
        <p className="text-muted-foreground">L’assistance répond en français, du lundi au samedi, de 8{NB}h à 20{NB}h.</p>
      </div>
      <Button asChild size="lg" variant="outline" className="h-12 rounded-full bg-card px-6 text-base">
        <a href="https://wa.me/" target="_blank" rel="noreferrer">
          <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
          Écrire à l’assistance
        </a>
      </Button>
    </section>
  )
}

export function HelpArticlePage({ slug }: { slug: string }) {
  const a = ARTICLES.find((x) => x.slug === slug)
  const cat = CATS.find((c) => c.id === a?.cat)
  if (!a)
    return (
      <SitePage>
        <div className="mx-auto flex max-w-xl flex-col items-start gap-4 px-4 py-16">
          <h1 className="text-3xl font-semibold">Article introuvable</h1>
          <Button asChild variant="outline" className="h-11 rounded-full px-5"><a href="#/site/aide">Retour au centre d’aide</a></Button>
        </div>
      </SitePage>
    )
  const related = ARTICLES.filter((x) => x.cat === a.cat && x.slug !== a.slug)
  return (
    <SitePage>
      <article className="mx-auto flex max-w-2xl flex-col gap-6 px-4 py-10 md:py-14">
        <nav aria-label="Fil d’Ariane" className="text-sm text-muted-foreground">
          <a href="#/site/aide" className="inline-flex min-h-8 items-center hover:text-foreground">Centre d’aide</a>
          <span aria-hidden> / </span>
          <span>{cat?.label}</span>
        </nav>
        <header className="flex flex-col gap-2">
          <h1 className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.035em] text-balance md:text-[3rem]">{a.title}</h1>
          <p className="text-lg text-muted-foreground">{a.summary}</p>
        </header>
        {a.body.map((b, i) => (
          <div key={i}>
            {b.p && <p className="text-[17px] leading-relaxed text-pretty">{b.p}</p>}
            {b.steps && (
              <ol className="flex flex-col gap-3">
                {b.steps.map((s, j) => (
                  <li key={j} className="flex gap-3 text-[17px] leading-relaxed">
                    <span className="mt-0.5 grid size-7 shrink-0 place-items-center rounded-full bg-foreground text-sm font-semibold text-background tabular">{j + 1}</span>
                    <span>{s}</span>
                  </li>
                ))}
              </ol>
            )}
            {b.note && (
              <p className="flex gap-3 rounded-2xl bg-info-soft px-4 py-3 text-info">
                <HugeiconsIcon icon={InformationCircleIcon} strokeWidth={2} className="mt-0.5 size-5 shrink-0" />
                {b.note}
              </p>
            )}
          </div>
        ))}
        {related.length > 0 && (
          <section aria-labelledby="related-help" className="mt-6 flex flex-col gap-2 border-t border-border/70 pt-6">
            <h2 id="related-help" className="font-semibold">Dans la même rubrique</h2>
            <ArticleList items={related} compact />
          </section>
        )}
        <ContactBlock />
      </article>
    </SitePage>
  )
}

/* ============================== Textes légaux ============================== */

/** Emplacement d'une information à fournir par Butiki, bien visible dans le projet. */
/** Adresse de contact de Butiki (celle de son créateur, tant qu'il n'y a pas d'adresse dédiée). */
function Mail() {
  return <a href="mailto:koffijackson21@gmail.com" className="font-medium text-primary-ink underline-offset-2 hover:underline">koffijackson21@gmail.com</a>
}

function Todo({ children }: { children: ReactNode }) {
  return <mark className="rounded bg-warning-soft px-1 text-warning">[à compléter{NB}: {children}]</mark>
}

type LegalKind = "cgu" | "confidentialite" | "mentions"
const LEGAL_TITLES: Record<LegalKind, string> = {
  cgu: "Conditions d’utilisation",
  confidentialite: "Politique de confidentialité",
  mentions: "Mentions légales",
}

function LegalSection({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-3">
      <h2 className="text-xl font-semibold tracking-tight">{title}</h2>
      <div className="flex flex-col gap-3 leading-relaxed text-foreground/90 [&_li]:ml-5 [&_li]:list-disc">{children}</div>
    </section>
  )
}

export function LegalPage({ kind }: { kind: LegalKind }) {
  return (
    <SitePage>
      <article className="mx-auto flex max-w-2xl flex-col gap-8 px-4 py-10 md:py-14">
        <header className="flex flex-col gap-3">
          <h1 className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.035em] md:text-[3rem]">{LEGAL_TITLES[kind]}</h1>
          <p role="note" className="flex gap-3 rounded-2xl bg-warning-soft px-4 py-3 text-sm text-warning">
            <HugeiconsIcon icon={InformationCircleIcon} strokeWidth={2} className="mt-0.5 size-5 shrink-0" />
            <span>
              <span className="font-semibold">Projet de texte, pas encore valable.</span> Rédigé pour servir de base, il doit être relu et validé par un juriste avant toute publication. Les passages entre crochets restent à compléter. Ce projet vise la Côte d’Ivoire{NB}: chaque pays où Butiki ouvre a sa propre loi sur les données et le commerce en ligne, à adapter.
            </span>
          </p>
          <nav aria-label="Autres textes légaux" className="flex flex-wrap gap-x-4 text-sm">
            {(Object.keys(LEGAL_TITLES) as LegalKind[]).filter((k) => k !== kind).map((k) => (
              <a key={k} href={`#/site/${k}`} className="inline-flex min-h-8 items-center font-medium text-primary-ink underline-offset-2 hover:underline">{LEGAL_TITLES[k]}</a>
            ))}
          </nav>
        </header>
        {kind === "cgu" && <Cgu />}
        {kind === "confidentialite" && <Privacy />}
        {kind === "mentions" && <Mentions />}
      </article>
    </SitePage>
  )
}

function Cgu() {
  return (
    <>
      <LegalSection title="1. Objet">
        <p>Ces conditions régissent l’utilisation de Butiki, service en ligne qui permet à un commerçant (le «{NB}Commerçant{NB}») de créer et de gérer une boutique en ligne, et à ses clients d’y commander. Elles s’appliquent dès la création d’un compte.</p>
      </LegalSection>
      <LegalSection title="2. Le service">
        <p>Butiki fournit l’outil{NB}: la boutique, le catalogue, la gestion des commandes et la connexion aux moyens de paiement. Butiki n’est pas le vendeur des produits proposés dans les boutiques. Chaque Commerçant vend en son nom et reste seul responsable de ses produits, de ses prix, de ses livraisons et de ses relations avec ses clients.</p>
      </LegalSection>
      <LegalSection title="3. Compte et signature électronique">
        <ul>
          <li>Le compte se crée avec Google, avec une adresse e-mail ou avec un numéro de téléphone, chacun confirmé par un code à usage unique. Le numéro de téléphone du Commerçant est toujours vérifié par SMS. Un numéro ne peut ouvrir qu’un seul essai gratuit.</li>
          <li>Le Commerçant garde ses codes confidentiels et reste responsable des actions faites depuis son compte, y compris par les employés qu’il invite. La validation en deux étapes est obligatoire pour encaisser en ligne.</li>
          <li>En acceptant ces conditions depuis son compte vérifié, le Commerçant les signe électroniquement. Ce procédé l’identifie et reste lié à la version acceptée, dont la date et la version sont conservées (loi n°{NB}2013-546 du 30 juillet 2013, article{NB}36).</li>
          <li>Personne n’est obligé de signer électroniquement (article{NB}39){NB}: le Commerçant peut demander une version papier à signer en écrivant à <Mail />.</li>
        </ul>
      </LegalSection>
      <LegalSection title="4. Essai, offres et paiement de l’abonnement">
        <ul>
          <li>L’essai gratuit dure {TRIAL_DAYS}{NB}jours. Pendant l’essai, la boutique n’est pas ouverte au public.</li>
          <li>La mise en ligne nécessite le choix d’une offre payante (Essentiel, Pro ou Business) et le paiement du premier mois. Les prix en vigueur sont affichés sur la page Tarifs.</li>
          <li>L’abonnement est mensuel et sans engagement. À défaut de paiement, la boutique est mise en pause sans suppression des données.</li>
          <li>Butiki ne prélève aucune commission sur les ventes du Commerçant.</li>
        </ul>
      </LegalSection>
      <LegalSection title="5. Paiements des clients">
        <p>Les paiements des clients sont encaissés directement sur les comptes que le Commerçant ouvre lui-même auprès de Wave ou d’un prestataire de paiement par carte. Butiki ne reçoit, ne détient et ne reverse aucun fonds. Les frais de ces prestataires sont fixés par leurs propres conditions. Les remboursements sont faits depuis le compte du Commerçant.</p>
      </LegalSection>
      <LegalSection title="6. Obligations du Commerçant">
        <p>Le Commerçant vend en son nom. Il respecte la loi n°{NB}2013-546 du 30 juillet 2013 relative aux transactions électroniques, ainsi que ses obligations fiscales et commerciales. Butiki lui fournit les outils correspondants{NB}:</p>
        <ul>
          <li><span className="font-medium">Son identité (article{NB}5)</span>{NB}: nom ou raison sociale, adresse, e-mail et téléphone, et s’il y a lieu RCCM, capital et compte contribuable. Il les renseigne dans «{NB}Informations légales{NB}»{NB}; ils s’affichent dans la page «{NB}Conditions de vente{NB}» de sa boutique. La boutique ne peut pas être publiée sans eux.</li>
          <li><span className="font-medium">Des prix clairs (article{NB}6)</span>{NB}: dans la monnaie de son pays, en indiquant si les taxes sont comprises. Les frais de livraison s’affichent avant la confirmation.</li>
          <li><span className="font-medium">La bonne exécution des commandes (article{NB}7)</span>{NB}: le Commerçant en est responsable envers son client, y compris lorsqu’il confie la livraison à un tiers.</li>
          <li><span className="font-medium">Des publicités identifiables (articles{NB}10 et{NB}11)</span>{NB}: bannières et offres au nom de la boutique, avec les conditions des promotions affichées clairement.</li>
          <li><span className="font-medium">Des messages consentis (articles{NB}14 et{NB}15)</span>{NB}: pas d’offre par SMS, WhatsApp ou e-mail sans l’accord préalable du client, et toujours un moyen gratuit d’arrêter (STOP).</li>
          <li><span className="font-medium">Une commande en étapes (articles{NB}21 et{NB}22)</span>{NB}: le client voit le récapitulatif et le total, peut corriger avant de confirmer, puis reçoit un accusé de réception par SMS.</li>
          <li>Ne pas proposer de produits interdits par la loi ou par la liste publiée par Butiki (médicaments sans autorisation, contrefaçons, armes, etc.).</li>
        </ul>
        <p className="text-sm text-muted-foreground">Pour information, la loi punit le non-respect de ses articles{NB}5 à{NB}11 et{NB}14 d’un emprisonnement d’un à cinq ans et d’une amende de 1{NB}000{NB}000 à 10{NB}000{NB}000{NB}FCFA, ou de l’une de ces peines (articles{NB}13 et{NB}14).</p>
      </LegalSection>
      <LegalSection title="6 bis. Vérification et lutte contre la fraude">
        <p>Pour encaisser en ligne, le Commerçant fait vérifier son identité (pièce officielle et photo du visage). Butiki analyse les signaux de risque, peut demander des justificatifs, suspendre le paiement en ligne ou la boutique, et traite les signalements des clients. «{NB}Vendeur vérifié par Butiki{NB}» n’est affiché qu’après une vérification réussie.</p>
      </LegalSection>
      <LegalSection title="7. Modération et suspension">
        <p>Butiki peut retirer un produit interdit ou suspendre une boutique en cas de manquement grave ou répété. Le Commerçant est prévenu, avec le motif. Les données ne sont pas supprimées du fait d’une suspension.</p>
      </LegalSection>
      <LegalSection title="8. Disponibilité et responsabilité">
        <p>Butiki fait ses meilleurs efforts pour assurer la disponibilité du service, sans pouvoir la garantir en permanence, notamment en cas d’indisponibilité d’un prestataire (Wave, opérateur SMS, hébergeur). <Todo>limites de responsabilité, à rédiger avec le juriste</Todo></p>
      </LegalSection>
      <LegalSection title="9. Données personnelles">
        <p>Le traitement des données personnelles est décrit dans la <a href="#/site/confidentialite" className="font-medium text-primary-ink underline-offset-2 hover:underline">politique de confidentialité</a>.</p>
      </LegalSection>
      <LegalSection title="10. Conservation des commandes">
        <p>Les commandes, leurs accusés de réception et les factures d’abonnement sont conservés dix ans sous une forme qui ne peut pas être modifiée, avec leur date et leur origine, et restent consultables (loi n°{NB}2013-546, article{NB}40).</p>
      </LegalSection>
      <LegalSection title="11. Résiliation">
        <p>Le Commerçant peut arrêter son abonnement à tout moment. Il peut exporter ses produits et ses commandes avant la fermeture de son compte. Les documents soumis à l’article{NB}40 restent conservés pendant leur durée légale. <Todo>durée de conservation des autres données après résiliation</Todo></p>
      </LegalSection>
      <LegalSection title="12. Droit applicable">
        <p>Ces conditions sont soumises au droit ivoirien. Les ventes faites dans les boutiques relèvent du droit ivoirien dès que le vendeur ou l’acheteur est établi ou réside en Côte d’Ivoire (articles{NB}8 et{NB}9). Dans les autres pays, la loi locale s’applique{NB}: <Todo>adaptation pays par pays (par exemple, loi sénégalaise n°{NB}2008-08 sur les transactions électroniques)</Todo>. <Todo>juridiction compétente et procédure de règlement amiable</Todo></p>
      </LegalSection>
      <LegalSection title="Textes de référence">
        <ul>
          <li>Loi n°{NB}2013-546 du 30 juillet 2013 relative aux transactions électroniques, en particulier les chapitres{NB}III (commerce électronique), IV (publicité), V (contrat), VII (sécurisation et signature électronique, articles{NB}36 à{NB}39) et VIII (archivage).</li>
          <li>Décret n°{NB}2014-106 du 12 mars 2014 sur l’écrit et la signature sous forme électronique.</li>
          <li>Loi n°{NB}2013-450 du 19 juin 2013 relative à la protection des données à caractère personnel.</li>
        </ul>
        <p className="text-sm text-muted-foreground">Textes consultés sur loidici.biz et sur la copie de la loi publiée par l’ONUDC. À vérifier avec le Journal officiel.</p>
      </LegalSection>
      <p className="text-sm text-muted-foreground">Version projet du 3 décembre 2026.</p>
    </>
  )
}

function Privacy() {
  return (
    <>
      <LegalSection title="1. Qui est responsable">
        <p>Le responsable du traitement est Koffi Koffi Jacques-son, éditeur de Butiki, à Abidjan (Côte d’Ivoire), joignable à <Mail />. <Todo>raison sociale, si Butiki est exploité par une société</Todo> Pour les données des clients d’une boutique, le Commerçant est responsable de l’usage qu’il en fait pour ses ventes{NB}; Butiki les traite pour son compte.</p>
        <p>Ce traitement relève de la loi n°{NB}2013-450 du 19 juin 2013 relative à la protection des données à caractère personnel. L’autorité de protection est l’ARTCI (Autorité de régulation des télécommunications/TIC de Côte d’Ivoire). <Todo>numéro de déclaration ou d’autorisation auprès de l’ARTCI</Todo></p>
      </LegalSection>
      <LegalSection title="2. Données collectées">
        <ul>
          <li>Commerçants{NB}: nom, numéro de téléphone, nom et adresse de la boutique, adresse e-mail, informations de connexion. Avec «{NB}Continuer avec Google{NB}», Google nous transmet seulement votre nom, votre adresse e-mail et votre photo de profil{NB}; nous ne recevons jamais votre mot de passe Google.</li>
          <li>Vérification d’identité des commerçants qui encaissent en ligne{NB}: photos de la pièce d’identité et du visage, conservées chiffrées et vues seulement par l’équipe de vérification, pour lutter contre la fraude.</li>
          <li>Sécurité{NB}: appareils et adresses IP de connexion, tentatives refusées, pour détecter les accès suspects.</li>
          <li>Clients des boutiques{NB}: nom, numéro de téléphone, adresse de livraison (commune, quartier, repère), contenu des commandes.</li>
          <li>Paiements{NB}: statut et référence de la transaction transmis par Wave ou le prestataire carte. Butiki ne voit ni ne conserve les numéros de carte ni les codes Wave.</li>
          <li>Mesure d’audience{NB}: nombre de visites des boutiques, sans outil publicitaire.</li>
        </ul>
      </LegalSection>
      <LegalSection title="3. Pourquoi">
        <ul>
          <li>Fournir le service{NB}: créer la boutique, prendre et suivre les commandes, envoyer les SMS de confirmation et de suivi.</li>
          <li>Facturer l’abonnement et respecter les obligations comptables et fiscales.</li>
          <li>Assurer la sécurité du service et lutter contre la fraude.</li>
          <li>Envoyer des offres par SMS, WhatsApp ou e-mail seulement avec votre accord préalable, avec un moyen gratuit d’arrêter (loi n°{NB}2013-546, articles{NB}14 et{NB}15).</li>
        </ul>
        <p>Les données ne sont ni vendues ni louées.</p>
      </LegalSection>
      <LegalSection title="4. Destinataires">
        <p>Le Commerçant pour les commandes de sa boutique, les prestataires techniques strictement nécessaires (hébergement, envoi de SMS, paiements), et les autorités lorsque la loi l’exige. <Todo>liste des sous-traitants et pays d’hébergement{NB}; encadrement des transferts hors de Côte d’Ivoire</Todo></p>
      </LegalSection>
      <LegalSection title="5. Durée de conservation">
        <ul>
          <li>Commandes, accusés de réception et factures{NB}: dix ans, sans modification possible (loi n°{NB}2013-546, article{NB}40).</li>
          <li>Compte du Commerçant{NB}: tant qu’il est ouvert, puis <Todo>durée après fermeture</Todo>.</li>
          <li>Documents de vérification d’identité{NB}: <Todo>durée, à fixer avec le juriste et l’ARTCI</Todo>.</li>
          <li>Journaux de connexion et de sécurité{NB}: <Todo>durée</Todo>.</li>
        </ul>
      </LegalSection>
      <LegalSection title="6. Vos droits">
        <p>Vous pouvez demander l’accès à vos données, leur rectification, leur suppression, et vous opposer à leur traitement pour un motif légitime. Écrivez à <Mail />, en précisant «{NB}Données personnelles{NB}» dans l’objet. Vous pouvez aussi saisir l’ARTCI.</p>
      </LegalSection>
      <LegalSection title="7. Sécurité">
        <p>Les échanges sont chiffrés (HTTPS). Les clés de paiement des Commerçants sont enregistrées chiffrées et ne sont jamais réaffichées. L’accès de l’équipe Butiki est limité, tracé dans un journal, et le support n’a qu’un accès en lecture.</p>
      </LegalSection>
      <p className="text-sm text-muted-foreground">Version projet du 3 décembre 2026.</p>
    </>
  )
}

function Mentions() {
  return (
    <>
      <LegalSection title="Éditeur">
        <ul>
          <li>Éditeur et créateur de Butiki{NB}: Koffi Koffi Jacques-son</li>
          <li>Directeur de la publication{NB}: Koffi Koffi Jacques-son</li>
          <li>Adresse{NB}: Abidjan, Côte d’Ivoire <Todo>adresse postale complète</Todo></li>
          <li>Contact{NB}: <Mail />, <a href="tel:+2250595069149" className="font-medium text-primary-ink underline-offset-2 hover:underline">+225{NB}05{NB}95{NB}06{NB}91{NB}49</a></li>
          <li>Raison sociale, forme, capital, RCCM et compte contribuable{NB}: <Todo>à l’immatriculation de la société qui exploitera Butiki</Todo></li>
        </ul>
      </LegalSection>
      <LegalSection title="Conception et développement">
        <p>
          Butiki est conçu et développé par Koffi Koffi Jacques-son, développeur web à Abidjan{NB}: interface en React et TypeScript, serveur prévu en Java avec Spring{NB}Boot. Ses autres projets sont sur{" "}
          <a href="https://github.com/Jackson-git-lab" target="_blank" rel="noreferrer" className="font-medium text-primary-ink underline-offset-2 hover:underline">GitHub (Jackson-git-lab)</a>.
        </p>
      </LegalSection>
      <LegalSection title="Hébergement">
        <p><Todo>nom, adresse et pays de l’hébergeur</Todo></p>
      </LegalSection>
      <LegalSection title="Marques">
        <p>Le nom Butiki et son logo appartiennent à Koffi Koffi Jacques-son. <Todo>numéro de dépôt OAPI, une fois la marque déposée</Todo> Wave et Visa sont des marques de leurs propriétaires respectifs. Butiki n’est ni partenaire ni affilié à ces sociétés{NB}; il se connecte aux comptes que les Commerçants ouvrent eux-mêmes.</p>
      </LegalSection>
      <LegalSection title="Boutiques">
        <p>Chaque boutique est éditée par son Commerçant, qui en est responsable. Ses informations légales (nom ou raison sociale, adresse, e-mail, téléphone, et s’il y a lieu RCCM) figurent dans la page «{NB}Conditions de vente{NB}» de sa boutique, comme le demande l’article{NB}5 de la loi n°{NB}2013-546.</p>
      </LegalSection>
      <p className="text-sm text-muted-foreground">Version projet du 3 décembre 2026.</p>
    </>
  )
}
