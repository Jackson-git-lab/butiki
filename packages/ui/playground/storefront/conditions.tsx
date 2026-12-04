/*
 * Conditions de vente et informations légales d'une boutique.
 * Construites à partir des réglages du commerçant, pour respecter la loi ivoirienne n° 2013-546
 * du 30 juillet 2013 relative aux transactions électroniques (art. 5, 6, 7, 8, 11, 14, 15, 21, 22 et 40).
 */
import type { ReactNode } from "react"

import { formatFCFA } from "../../src/lib/utils"
import { getCountry, intlPhone } from "../../src/lib/countries"
import { shopExample } from "../data"
import { useProto } from "../store"
import { NB, StoreFrame, StoreTitle } from "./frame"

function Sec({ id, title, law, children }: { id: string; title: string; law?: string; children: ReactNode }) {
  // Les articles cités sont ceux de la loi ivoirienne : on ne les affiche qu'en Côte d'Ivoire.
  if (getCountry().code !== "CI") law = undefined
  return (
    <section aria-labelledby={id} className="flex flex-col gap-3 border-t border-border/70 pt-6">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
        <h2 id={id} className="sf-display text-xl">{title}</h2>
        {law && <span className="text-xs text-muted-foreground">{law}</span>}
      </div>
      <div className="flex flex-col gap-2.5 leading-relaxed text-foreground/90 [&_li]:ml-5 [&_li]:list-disc">{children}</div>
    </section>
  )
}

/** Prix « taxes comprises » ou « hors taxes », selon le réglage du vendeur (art. 6). */
export function useTaxLabel() {
  const { legal } = useProto()
  return legal && !legal.taxesIncluded ? "Hors taxes" : "Taxes comprises"
}

export function ConditionsPage() {
  const proto = useProto()
  const l = proto.legal
  const tax = useTaxLabel()
  const methods = [proto.wave.connected && "Wave", proto.card.connected && "carte Visa", proto.cod && "paiement à la livraison"].filter(Boolean) as string[]
  const promos = proto.promos.filter((p) => p.active)
  return (
    <StoreFrame>
      <article className="mx-auto flex w-full max-w-2xl flex-col gap-8 px-5 pt-8 pb-16 md:pt-12">
        <header className="flex flex-col gap-2">
          <StoreTitle>Conditions de vente</StoreTitle>
          <p className="text-muted-foreground">Qui vend, à quel prix, comment commander et ce qui se passe ensuite.</p>
        </header>

        <Sec id="cv-vendeur" title="Le vendeur" law="Loi n° 2013-546, art. 5">
          {l ? (
            <dl className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)] gap-x-4 gap-y-2 text-sm">
              {([
                ["Nom ou raison sociale", l.name],
                ["Adresse", l.address],
                ["E-mail", l.email],
                ["Téléphone", intlPhone(l.phone)],
                ...(l.rccm ? [["RCCM", l.rccm]] : []),
                ...(l.ncc ? [["Compte contribuable", l.ncc]] : []),
                ...(l.capital ? [["Capital social", l.capital]] : []),
              ] as Array<[string, string]>).map(([k, v]) => (
                <div key={k} className="contents">
                  <dt className="text-muted-foreground">{k}</dt>
                  <dd className="tabular">{v}</dd>
                </div>
              ))}
            </dl>
          ) : (
            <p role="note" className="rounded-xl bg-warning-soft px-4 py-3 text-sm text-warning">
              Aperçu{NB}: le vendeur n’a pas encore rempli ses informations légales (Paramètres, Informations légales). La boutique ne peut pas être publiée sans elles.
            </p>
          )}
          <p className="text-sm">{proto.shopName} vend en son propre nom. Butiki fournit seulement l’outil de la boutique et n’est pas le vendeur.</p>
        </Sec>

        <Sec id="cv-prix" title="Les prix" law="Art. 6">
          <ul>
            <li>Les prix sont indiqués en {getCountry().currencyLabel}, {tax.toLowerCase()}.</li>
            <li>La livraison n’est pas comprise dans le prix des articles{NB}: ses frais dépendent de la commune et s’affichent avant la confirmation.</li>
            {proto.zones.map((z) => (
              <li key={z.id}>{z.name}{NB}: {formatFCFA(z.fee)}, sous {z.delay}.</li>
            ))}
            {Number.isFinite(proto.freeFrom) && <li>Livraison offerte dès {formatFCFA(proto.freeFrom)} d’achats.</li>}
            {proto.pickup && <li>Retrait gratuit à la boutique, {shopExample.address}.</li>}
          </ul>
        </Sec>

        <Sec id="cv-commander" title="Comment commander" law="Art. 21 et 22">
          <ol className="flex flex-col gap-2 [&>li]:ml-5 [&>li]:list-decimal">
            <li>Vous ajoutez des articles au panier. Vous pouvez changer les quantités ou retirer un article à tout moment.</li>
            <li>Vous indiquez votre nom, votre téléphone et l’adresse de livraison, ou le retrait à la boutique.</li>
            <li>Vous voyez le récapitulatif complet{NB}: articles, frais de livraison, remise et total. Vous pouvez encore tout corriger avec «{NB}Modifier{NB}».</li>
            <li>Vous confirmez en payant, ou en choisissant le paiement à la livraison. La commande est alors passée.</li>
          </ol>
          <p>Dès la commande reçue, un accusé de réception vous est envoyé par SMS, avec le numéro de commande et le lien de suivi.</p>
          <p>La boutique est en français. Aucun compte n’est nécessaire pour commander.</p>
        </Sec>

        <Sec id="cv-paiement" title="Le paiement">
          <p>{methods.length ? `Moyens acceptés : ${methods.join(", ")}.` : "Aucun moyen de paiement n’est encore connecté."} L’argent va directement au vendeur. Personne, ni la boutique ni Butiki, ne vous demandera votre code secret Wave ni le code reçu par SMS.</p>
          <p>Les articles sont réservés 15{NB}minutes pendant un paiement en ligne. Si le paiement échoue, la commande n’est pas validée et rien n’est prélevé.</p>
        </Sec>

        <Sec id="cv-livraison" title="Livraison, échange et responsabilité" law="Art. 7">
          <p>Le vendeur est responsable de la bonne exécution de votre commande, y compris lorsqu’il fait appel à un livreur. Échange possible sous 7{NB}jours si la taille ne convient pas, selon <a href="#/boutique/livraison-retours" className="font-medium underline underline-offset-2">les conditions de livraison et de retour</a>.</p>
        </Sec>

        {promos.length > 0 && (
          <Sec id="cv-promos" title="Codes promo en cours" law="Art. 11">
            <ul>
              {promos.map((p) => (
                <li key={p.code}>
                  <span className="font-medium">{p.code}</span>{NB}: {p.kind === "pourcentage" ? `−${p.value} % sur les articles` : p.kind === "montant" ? `${formatFCFA(p.value)} de remise` : "livraison offerte"}
                  {p.minimum > 0 ? `, dès ${formatFCFA(p.minimum)} d’achats` : ""}
                  {p.ends ? `, jusqu’au ${p.ends}` : ""}
                  {p.limit ? `, dans la limite de ${p.limit} utilisations` : ""}. Un seul code par commande.
                </li>
              ))}
            </ul>
          </Sec>
        )}

        <Sec id="cv-donnees" title="Vos données et nos messages" law="Art. 14, 15 et 40">
          <ul>
            <li>Votre nom, votre téléphone et votre adresse servent seulement à préparer et livrer votre commande.</li>
            <li>Vous ne recevez des offres par SMS que si vous l’avez accepté. Répondez STOP pour ne plus en recevoir, sans frais autres que l’envoi.</li>
            <li>Votre commande et son accusé de réception sont conservés dix ans, sans modification possible, et restent consultables avec votre lien de suivi.</li>
          </ul>
        </Sec>

        <Sec id="cv-litige" title={"Un problème\u202f?"} law="Art. 8">
          <p>Contactez d’abord {proto.shopName}{l ? ` au ${intlPhone(l.phone)} ou à ${l.email}` : ""}. Si le problème n’est pas réglé, vous pouvez <a href="#/boutique/signaler" className="font-medium underline underline-offset-2">signaler la boutique à Butiki</a>. {getCountry().code === "CI" ? "Le droit ivoirien s’applique dès que le vendeur ou l’acheteur est établi en Côte d’Ivoire." : `Le droit applicable est celui du pays du vendeur (${getCountry().name}), à confirmer avec un juriste.`}</p>
        </Sec>
      </article>
    </StoreFrame>
  )
}
