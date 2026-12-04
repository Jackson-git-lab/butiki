/*
 * Messages envoyés par Butiki au nom de la boutique (aux clients) ou au commerçant.
 * Les messages de commande sont obligatoires (accusé de réception : loi n° 2013-546, art. 22) ;
 * les offres ne partent qu'avec l'accord du client et contiennent toujours STOP (art. 14 et 15).
 */
import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { LockIcon, Mail01Icon, Message01Icon, WhatsappIcon } from "@hugeicons/core-free-icons"

import { Badge } from "../../src/components/ui/badge"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Label } from "../../src/components/ui/label"
import { Switch } from "../../src/components/ui/switch"
import { ToggleGroup, ToggleGroupItem } from "../../src/components/ui/toggle-group"
import { PageHeader } from "../../src/components/commerce"
import { cn, formatFCFA } from "../../src/lib/utils"
import { getCountry } from "../../src/lib/countries"
import { TRIAL_DAYS_LEFT } from "../data"
import { useProto } from "../store"
import { ExampleNotice } from "./shared"

const NB = " "
type Channel = "SMS" | "WhatsApp" | "E-mail"
interface Msg {
  id: string
  title: string
  when: string
  channels: Channel[]
  /** Obligatoire : ne peut pas être désactivé. */
  required?: string
  law?: string
  text: string
}

/** Nombre de SMS facturés : 160 caractères pour un SMS simple, 153 par partie au-delà (70/67 avec accents hors GSM). */
function smsParts(t: string) {
  const gsm = /^[\x20-\x7E\n£¥èéùìòÇØøÅåÄÖÑÜ§äöñüàÉ€]*$/.test(t)
  const one = gsm ? 160 : 70
  const many = gsm ? 153 : 67
  return t.length <= one ? 1 : Math.ceil(t.length / many)
}

function useMessages() {
  const { shopName } = useProto()
  const shop = shopName
  const link = "exemple.butiki.ci/s/7KQ2"
  const total = formatFCFA(17000)
  const toClients: Msg[] = [
    { id: "c-ack", title: "Commande reçue", when: "Dès que le client commande", channels: ["SMS", "WhatsApp"], required: "Accusé de réception obligatoire", law: "Loi n° 2013-546, art. 22", text: `${shop} : commande n° 1049 enregistrée, total ${total}. Suivez-la ici : ${link}` },
    { id: "c-paid", title: "Paiement confirmé", when: "Quand Wave ou la banque confirme", channels: ["SMS", "WhatsApp"], required: "Obligatoire", text: `${shop} : paiement de ${total} confirmé pour la commande n° 1049. Merci ! Suivi : ${link}` },
    { id: "c-failed", title: "Paiement non abouti", when: "Si le paiement échoue ou expire", channels: ["SMS"], text: `${shop} : le paiement de la commande n° 1049 n’a pas abouti. Rien n’a été prélevé. Réessayer : ${link}` },
    { id: "c-ship", title: "Commande expédiée", when: "Quand vous la marquez « Expédiée »", channels: ["SMS", "WhatsApp"], text: `${shop} : votre commande n° 1049 est en route. Le livreur vous appelle avant de passer. Suivi : ${link}` },
    { id: "c-done", title: "Commande livrée", when: "Quand vous la marquez « Livrée »", channels: ["SMS"], text: `${shop} : commande n° 1049 livrée. Merci ! Un souci de taille ? Échange sous 7 jours : ${link}` },
    { id: "c-code", title: "Code de connexion du client", when: "Quand le client se connecte à son compte", channels: ["SMS"], required: "Obligatoire", text: `${shop} : votre code est 482913. Ne le donnez à personne, y compris à la boutique.` },
  ]
  const toYou: Msg[] = [
    { id: "m-order", title: "Nouvelle commande", when: "À chaque commande", channels: ["SMS", "WhatsApp"], text: `BUTIKI : nouvelle commande n° 1049, ${total}, payée par Wave. Voir : butiki.ci/c/1049` },
    { id: "m-stock", title: "Stock bas", when: "Quand un produit passe sous son seuil", channels: ["SMS", "E-mail"], text: `BUTIKI : plus que 2 « Bracelet en perles » en stock. Mettre à jour : butiki.ci/p/p2` },
    { id: "m-code", title: "Code de connexion", when: "À la connexion par SMS ou en deux étapes", channels: ["SMS"], required: "Obligatoire", text: `BUTIKI : votre code est 731 406. Butiki ne vous le demandera jamais par téléphone.` },
    { id: "m-device", title: "Nouvel appareil", when: "Connexion depuis un appareil inconnu", channels: ["SMS", "E-mail"], required: "Sécurité, obligatoire", text: `BUTIKI : nouvelle connexion à votre compte (Chrome sur Windows). Ce n’est pas vous ? Sécurisez votre compte : butiki.ci/securite` },
    { id: "m-kyc", title: "Identité vérifiée ou refusée", when: "Après l’examen de vos documents", channels: ["SMS", "E-mail"], required: "Obligatoire", text: `BUTIKI : votre identité est vérifiée. Vous pouvez encaisser en ligne. Vos clients voient « Vendeur vérifié par Butiki ».` },
    { id: "m-trial", title: "Fin de l’essai", when: `3 jours avant la fin (il reste ${TRIAL_DAYS_LEFT} jours)`, channels: ["SMS", "E-mail"], text: `BUTIKI : votre essai se termine dans 3 jours. Choisissez une offre pour ouvrir votre boutique : butiki.ci/offres` },
  ]
  const offers: Msg[] = [
    { id: "o-new", title: "Nouveautés et promotions", when: "Envoyé par vous, aux clients qui ont accepté", channels: ["SMS", "WhatsApp"], required: "Seulement avec l’accord du client", law: "Art. 10, 14 et 15", text: `Offre ${shop} : nouveaux sacs en pagne, −10 % avec BIENVENUE10 jusqu’au 31/12. exemple.butiki.ci STOP au 36 111` },
  ]
  return { toClients, toYou, offers }
}

/**
 * Texte d'un SMS réel : caractères de l'alphabet GSM seulement (apostrophe droite, guillemets droits, pas de ° ni ê),
 * sinon le message passe en Unicode et coûte deux à trois fois plus cher.
 */
export const toGsm = (t: string) =>
  t.replace(/[’‘]/g, "'").replace(/[«»]\s?|\s?[»]/g, '"').replace(/−/g, "-").replace(/\u00a0|\u202f/g, " ").replace(/n°\s?/g, "")

function Bubble({ sender, text }: { sender: string; text: string }) {
  return (
    <div className="flex flex-col gap-1">
      <span className="text-[11px] font-semibold text-muted-foreground">{sender}</span>
      {/* data-sms : texte brut d'un SMS, volontairement sans typographie française (voir toGsm) */}
      <p data-sms="" className="max-w-[340px] rounded-2xl rounded-tl-md bg-muted px-3.5 py-2.5 text-sm leading-snug text-pretty">{text}</p>
    </div>
  )
}

const ICON: Record<Channel, typeof Message01Icon> = { SMS: Message01Icon, WhatsApp: WhatsappIcon, "E-mail": Mail01Icon }

function MessageRow({ m, sender }: { m: Msg; sender: string }) {
  const [on, setOn] = useState(true)
  const text = toGsm(m.text)
  const parts = smsParts(text)
  return (
    <li className="grid gap-4 border-b border-border/70 px-6 py-5 last:border-0 md:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]">
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="font-semibold">{m.title}</h2>
          {m.required && (
            <Badge variant="neutral">
              <HugeiconsIcon icon={LockIcon} strokeWidth={2} />
              {m.required}
            </Badge>
          )}
        </div>
        <p className="text-sm text-muted-foreground">{m.when}</p>
        <div className="flex flex-wrap items-center gap-1.5">
          {m.channels.map((c) => (
            <span key={c} className="inline-flex items-center gap-1 rounded-full bg-muted px-2.5 py-1 text-xs">
              <HugeiconsIcon icon={ICON[c]} strokeWidth={1.8} className="size-3.5" />
              {c}
            </span>
          ))}
          {m.law && <span className="text-xs text-muted-foreground">{m.law}</span>}
        </div>
        {!m.required && (
          <div className="mt-1 flex items-center gap-2">
            <Switch id={`msg-${m.id}`} checked={on} onCheckedChange={setOn} />
            <Label htmlFor={`msg-${m.id}`} className="text-sm font-normal">{on ? "Envoyé" : "Pas envoyé"}</Label>
          </div>
        )}
      </div>
      <div className={cn("flex flex-col gap-1.5", !on && "opacity-50")}>
        <Bubble sender={sender} text={text} />
        <span className="text-xs text-muted-foreground tabular">
          {text.length} caractères, {parts} SMS{parts > 1 ? " (message long)" : ""}
        </span>
      </div>
    </li>
  )
}

/** Aperçu d'un e-mail : la facture d'abonnement, envoyée par Butiki. */
function InvoiceEmail() {
  const { shopName, session } = useProto()
  return (
    <div className="overflow-hidden rounded-2xl bg-muted/60 p-4 md:p-6">
      <div className="mx-auto max-w-md overflow-hidden rounded-xl bg-white text-[#1d1d1f] shadow-card">
        <div className="flex items-center justify-between border-b border-black/5 px-5 py-3 text-xs text-[#6e6e73]">
          <span>De{NB}: Butiki &lt;factures@butiki.ci&gt;</span>
          <span>À{NB}: {session?.email ?? "vous"}</span>
        </div>
        <div className="flex flex-col gap-4 p-6">
          <p className="text-[13px] font-semibold text-[#3a2fa8]">butiki</p>
          <h3 className="text-xl font-semibold tracking-tight">Votre facture de décembre</h3>
          <p className="text-sm text-[#3a3a3c]">Bonjour, merci pour votre paiement. Votre boutique {shopName} reste en ligne jusqu’au 3 janvier 2027.</p>
          <dl className="flex flex-col gap-2 rounded-lg bg-[#f5f5f7] p-4 text-sm">
            {[
              ["Facture", "BTK-2026-000142"],
              ["Offre", "Essentiel, du 3 déc. au 2 janv."],
              ["Payé par", "Wave"],
              ["Total", formatFCFA(5000)],
            ].map(([k, v]) => (
              <div key={k} className="flex justify-between gap-3">
                <dt className="text-[#6e6e73]">{k}</dt>
                <dd className={cn("tabular", k === "Total" && "font-semibold")}>{v}</dd>
              </div>
            ))}
          </dl>
          <span className="grid h-10 place-items-center rounded-full bg-[#3a2fa8] text-sm font-semibold text-white">Télécharger la facture (PDF)</span>
          <p className="text-[11px] leading-relaxed text-[#6e6e73]">
            {"Facture conservée dix ans dans votre espace, Offre et facturation. Butiki ne vous demandera jamais vos codes par e-mail. Butiki, édité par Koffi Koffi Jacques-son, Abidjan, Côte d’Ivoire. Contact\u00a0: koffijackson21@gmail.com. [RCCM à compléter]"}
          </p>
        </div>
      </div>
      <p className="mt-3 text-center text-xs text-muted-foreground">Exemple de facture. Le numéro RCCM de Butiki reste à compléter.</p>
    </div>
  )
}

export function MessagesPage() {
  const { shopName } = useProto()
  const [tab, setTab] = useState<"clients" | "vous" | "offres">("clients")
  const m = useMessages()
  const short = shopName.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 11) || "BOUTIQUE"
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Messages" subtitle="Ce que Butiki envoie à vos clients en votre nom, et ce qu’il vous envoie à vous. Les SMS sont inclus dans votre offre." />
      <ToggleGroup type="single" value={tab} onValueChange={(v) => v && setTab(v as typeof tab)} variant="outline" aria-label="Destinataires" className="self-start">
        <ToggleGroupItem value="clients" className="px-4">À vos clients</ToggleGroupItem>
        <ToggleGroupItem value="vous" className="px-4">À vous</ToggleGroupItem>
        <ToggleGroupItem value="offres" className="px-4">Offres</ToggleGroupItem>
      </ToggleGroup>

      {tab === "clients" && (
        <Card className="gap-0 pb-0">
          <CardHeader className="pb-3">
            <CardTitle>Messages de commande</CardTitle>
            <CardDescription>Envoyés au nom de «{NB}{short}{NB}», le nom d’expéditeur de votre boutique (11 caractères au plus).</CardDescription>
          </CardHeader>
          <ul className="border-t border-border/70">{m.toClients.map((x) => <MessageRow key={x.id} m={x} sender={short} />)}</ul>
        </Card>
      )}
      {tab === "vous" && (
        <>
          <Card className="gap-0 pb-0">
            <CardHeader className="pb-3">
              <CardTitle>Alertes et sécurité</CardTitle>
              <CardDescription>Envoyées par «{NB}BUTIKI{NB}». Butiki ne vous demande jamais un code, votre code secret Wave ou votre clé API.</CardDescription>
            </CardHeader>
            <ul className="border-t border-border/70">{m.toYou.map((x) => <MessageRow key={x.id} m={x} sender="BUTIKI" />)}</ul>
          </Card>
          <Card>
            <CardHeader>
              <CardTitle>Facture d’abonnement</CardTitle>
              <CardDescription>Envoyée par e-mail après chaque paiement, et toujours disponible dans Offre et facturation.</CardDescription>
            </CardHeader>
            <CardContent><InvoiceEmail /></CardContent>
          </Card>
        </>
      )}
      {tab === "offres" && (
        <Card className="gap-0 pb-0">
          <CardHeader className="pb-3">
            <CardTitle>Offres envoyées par vous</CardTitle>
            <CardDescription>
              La loi interdit d’envoyer une offre par SMS ou WhatsApp sans l’accord préalable du client (n°{NB}2013-546, article{NB}14). Seuls les clients qui ont coché «{NB}Recevoir les nouveautés{NB}» la reçoivent{NB}; chaque message dit qu’il s’agit d’une offre, nomme la boutique et donne un moyen gratuit d’arrêter (STOP).
            </CardDescription>
          </CardHeader>
          <ul className="border-t border-border/70">{m.offers.map((x) => <MessageRow key={x.id} m={x} sender={short} />)}</ul>
          <p className="px-6 py-3 text-xs text-muted-foreground">Le numéro court de STOP dépend de l’opérateur SMS{NB}: à confirmer. Pays{NB}: {getCountry().name}.</p>
        </Card>
      )}
    </div>
  )
}
