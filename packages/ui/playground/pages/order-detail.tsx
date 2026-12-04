import { useState } from "react"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import {
  Alert02Icon,
  Call02Icon,
  CheckmarkCircle02Icon,
  Clock01Icon,
  Copy01Icon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  Location01Icon,
  MoreHorizontalIcon,
  PrinterIcon,
  ShoppingBag01Icon,
  WhatsappIcon,
  Cancel01Icon,
  ArrowTurnBackwardIcon,
} from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Alert, AlertDescription, AlertTitle } from "../../src/components/ui/alert"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "../../src/components/ui/card"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "../../src/components/ui/dialog"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "../../src/components/ui/dropdown-menu"
import { Separator } from "../../src/components/ui/separator"
import { OrderStatusBadge, PageHeader, PaymentStatusBadge, Price, type OrderStatus, type PaymentStatus } from "../../src/components/commerce"
import { formatFCFA } from "../../src/lib/utils"
import { itemCount, linesOf, orders, type ExampleOrder } from "../data"
import { ExampleNotice, Thumb } from "./shared"
import { NotFoundPage } from "./todo"
import { getCountry, intlPhone } from "../../src/lib/countries"
import { RiskCard } from "./risk"

const NB = " "

/** Historique déduit de l'état de la commande (jamais un texte figé). */
function timelineOf(o: ExampleOrder, status: OrderStatus): Array<{ icon: IconSvgElement; label: string; tone?: string }> {
  const t: Array<{ icon: IconSvgElement; label: string; tone?: string }> = [{ icon: ShoppingBag01Icon, label: "Commande passée sur la boutique" }]
  if (o.payment === "reussi" || o.payment === "rembourse") t.push({ icon: CreditCardIcon, label: `Paiement ${o.method === "Wave" ? "Wave" : "par carte"} confirmé` })
  if (o.payment === "en_attente") t.push({ icon: Clock01Icon, label: "En attente de la confirmation Wave du client" })
  if (o.payment === "echoue") t.push({ icon: Alert02Icon, label: "Paiement Wave refusé", tone: "text-danger" })
  if (o.payment === "a_la_livraison") t.push({ icon: DeliveryTruck01Icon, label: "Paiement prévu à la livraison" })
  if (o.payment === "reussi" || o.payment === "a_la_livraison") t.push({ icon: CheckmarkCircle02Icon, label: "SMS de confirmation envoyé au client" })
  if (status === "expediee" || status === "livree") t.push({ icon: DeliveryTruck01Icon, label: "Commande expédiée, lien de suivi envoyé par SMS" })
  if (status === "livree") t.push({ icon: CheckmarkCircle02Icon, label: "Commande livrée" })
  if (status === "annulee") t.push({ icon: Cancel01Icon, label: "Commande annulée", tone: "text-danger" })
  if (status === "remboursee") t.push({ icon: ArrowTurnBackwardIcon, label: "Client remboursé" })
  return t
}

export function OrderDetailPage({ id }: { id: string }) {
  const found = orders.find((x) => x.id === id)
  if (!found) return <NotFoundPage />
  return <OrderDetail o={found} />
}

function OrderDetail({ o }: { o: ExampleOrder }) {
  // État local du prototype : rien n'est enregistré, la page revient à l'exemple au rechargement.
  const [status, setStatus] = useState<OrderStatus>(o.status)
  const [payment, setPayment] = useState<PaymentStatus>(o.payment)
  const [cancelOpen, setCancelOpen] = useState(false)
  const lines = linesOf(o)
  const subtotal = o.subtotal
  const timeline = timelineOf({ ...o, payment }, status)
  const paidOnline = payment === "reussi"
  const closed = status === "annulee" || status === "livree" || status === "remboursee"

  const next: { label: string; icon: IconSvgElement; to: OrderStatus; done: string; desc: string } | null =
    status === "payee" || status === "en_preparation" || (status === "nouvelle" && payment === "a_la_livraison")
      ? { label: "Marquer comme expédiée", icon: DeliveryTruck01Icon, to: "expediee", done: "Commande expédiée", desc: "Le client reçoit un SMS avec le lien de suivi." }
      : status === "expediee"
        ? { label: "Marquer comme livrée", icon: CheckmarkCircle02Icon, to: "livree", done: "Commande livrée", desc: "La commande passe dans l’historique." }
        : null

  const copyPhone = async () => {
    try {
      await navigator.clipboard.writeText(intlPhone(o.phone).replace(/\u00a0/g, " "))
      toast.success("Numéro copié")
    } catch {
      toast.error("Copie impossible", { description: `Notez le numéro${NB}: ${intlPhone(o.phone)}` })
    }
  }

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        back={{ href: "#/commandes", label: "Retour aux commandes" }}
        title={<span className="tabular">n°{NB}{o.id}</span>}
        meta={
          <span className="flex flex-wrap items-center gap-1.5">
            <PaymentStatusBadge status={payment} />
            <OrderStatusBadge status={status} />
            <span className="ml-1 text-sm text-muted-foreground">{o.date}</span>
          </span>
        }
        actions={
          <>
            <Button asChild variant="outline">
              <a href={`#/commandes/${o.id}/bon`}>
                <HugeiconsIcon icon={PrinterIcon} strokeWidth={2} />
                Bon de livraison
              </a>
            </Button>
            {!closed && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button variant="outline" size="icon" aria-label="Plus d’actions" className="size-9 flex-none!">
                    <HugeiconsIcon icon={MoreHorizontalIcon} strokeWidth={2} />
                  </Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end" className="w-56">
                  {paidOnline && (
                    <DropdownMenuItem
                      onSelect={() => {
                        setStatus("remboursee")
                        setPayment("rembourse")
                        toast.success("Client remboursé", { description: `Le montant est rendu depuis votre compte ${o.method === "Wave" ? "Wave Business" : "marchand carte"}.` })
                      }}
                    >
                      <HugeiconsIcon icon={ArrowTurnBackwardIcon} strokeWidth={2} />
                      Rembourser
                    </DropdownMenuItem>
                  )}
                  <DropdownMenuItem variant="destructive" onSelect={() => setCancelOpen(true)}>
                    <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} />
                    Annuler la commande
                  </DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>
            )}
          </>
        }
      />

      {payment === "en_attente" && (
        <Alert variant="warning">
          <HugeiconsIcon icon={Clock01Icon} strokeWidth={2} />
          <AlertTitle>Paiement en attente</AlertTitle>
          <AlertDescription>Le client n’a pas encore confirmé dans Wave. Les articles restent réservés 15{NB}minutes.</AlertDescription>
        </Alert>
      )}
      {payment === "echoue" && (
        <Alert variant="destructive">
          <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} />
          <AlertTitle>Paiement échoué</AlertTitle>
          <AlertDescription>Wave a refusé le paiement. Aucune somme n’a été prélevée au client.</AlertDescription>
        </Alert>
      )}

      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="flex min-w-0 flex-col gap-5">
          {/* Articles et action suivante */}
          <Card>
            <CardHeader>
              <CardTitle className="flex flex-wrap items-center gap-2">
                <OrderStatusBadge status={status} />
                <span className="tabular">{itemCount(o)} article{itemCount(o) > 1 ? "s" : ""}</span>
              </CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col">
              {lines.map((l) => (
                <div key={l.name + l.variant} className="flex items-center gap-3 border-b border-border/70 py-3 first:pt-0 last:border-0">
                  <Thumb src={l.image} className="size-12" />
                  <div className="min-w-0 flex-1">
                    <a href={`#/produits/${l.productId}`} className="block min-h-6 truncate text-sm leading-6 font-medium hover:underline">{l.name}</a>
                    {l.variant && <p className="truncate text-xs text-muted-foreground">{l.variant}</p>}
                    <p className="text-xs text-muted-foreground tabular sm:hidden">{formatFCFA(l.price)} × {l.qty}</p>
                  </div>
                  <span className="hidden text-sm text-muted-foreground tabular sm:inline">{formatFCFA(l.price)} × {l.qty}</span>
                  <Price amount={l.price * l.qty} className="shrink-0 justify-end text-sm sm:w-24" />
                </div>
              ))}
              {next && (
                <div className="flex justify-end pt-4">
                  <Button
                    className="w-full sm:w-auto"
                    onClick={() => {
                      setStatus(next.to)
                      toast.success(next.done, { description: next.desc })
                    }}
                  >
                    <HugeiconsIcon icon={next.icon} strokeWidth={2} />
                    {next.label}
                  </Button>
                </div>
              )}
            </CardContent>
          </Card>

          {/* Paiement */}
          <Card>
            <CardHeader>
              <CardTitle className="flex flex-wrap items-center gap-2">
                <PaymentStatusBadge status={payment} />
                <span>{o.method}</span>
              </CardTitle>
            </CardHeader>
            <CardContent>
              <dl className="grid grid-cols-[1fr_auto] gap-y-2 text-sm">
                <dt className="text-muted-foreground">Sous-total</dt>
                <dd className="text-right tabular">{formatFCFA(subtotal)}</dd>
                <dt className="text-muted-foreground">Livraison ({o.city})</dt>
                <dd className="text-right tabular">{o.shipping ? formatFCFA(o.shipping) : "Offerte"}</dd>
                <dt className="font-semibold">Total</dt>
                <dd className="text-right font-semibold tabular">{formatFCFA(o.total)}</dd>
              </dl>
              <Separator className="my-4" />
              <div className="flex items-center justify-between gap-3 text-sm">
                <span className="text-muted-foreground">
                  {payment === "reussi" && "Payé par le client"}
                  {payment === "rembourse" && "Remboursé au client"}
                  {payment === "a_la_livraison" && "À encaisser à la livraison"}
                  {payment === "en_attente" && "Reçu pour l’instant"}
                  {payment === "echoue" && "Reçu"}
                  {payment === "expire" && "Reçu"}
                </span>
                <span className="font-medium tabular">
                  {payment === "en_attente" || payment === "echoue" || payment === "expire" ? formatFCFA(0) : formatFCFA(o.total)}
                </span>
              </div>
              {(payment === "reussi" || payment === "rembourse") && (
                <p className="mt-2 text-xs text-muted-foreground">
                  {`Référence ${o.method === "Wave" ? "Wave" : "carte"}${NB}: EXEMPLE-${o.id}. Encaissé directement sur votre compte ${o.method === "Wave" ? "Wave Business" : "marchand carte"}.`}
                </p>
              )}
            </CardContent>
          </Card>

          {/* Historique */}
          <Card>
            <CardHeader>
              <CardTitle>Historique</CardTitle>
            </CardHeader>
            <CardContent>
              <ol className="relative flex flex-col gap-4 before:absolute before:top-2 before:bottom-2 before:left-[15px] before:w-px before:bg-border">
                {timeline.map((t) => (
                  <li key={t.label} className="relative flex items-center gap-3">
                    <span className="z-10 grid size-8 shrink-0 place-items-center rounded-full bg-card shadow-card">
                      <HugeiconsIcon icon={t.icon} strokeWidth={1.9} className={`size-4 ${t.tone ?? "text-muted-foreground"}`} />
                    </span>
                    <span className="flex-1 text-sm">{t.label}</span>
                  </li>
                ))}
              </ol>
            </CardContent>
          </Card>
        </div>

        {/* Colonne client */}
        <div className="flex flex-col gap-5">
          <RiskCard order={o} />
          <Card>
            <CardHeader>
              <CardTitle>Client</CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col gap-3 text-sm">
              <p className="font-medium">{o.customer}</p>
              <div className="flex items-center gap-2">
                <HugeiconsIcon icon={Call02Icon} strokeWidth={1.9} className="size-4 text-muted-foreground" />
                <span className="tabular">{intlPhone(o.phone)}</span>
                <Button variant="ghost" size="icon" aria-label="Copier le numéro" className="ml-auto size-9" onClick={copyPhone}>
                  <HugeiconsIcon icon={Copy01Icon} strokeWidth={2} />
                </Button>
              </div>
              <Button
                variant="outline"
                className="w-full"
                onClick={() => toast("Prototype", { description: "Dans l’application, ce bouton ouvre WhatsApp avec ce client." })}
              >
                <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                Écrire sur WhatsApp
              </Button>
            </CardContent>
          </Card>
          <Card>
            <CardHeader>
              <CardTitle>Livraison</CardTitle>
            </CardHeader>
            <CardContent className="flex gap-2 text-sm">
              <HugeiconsIcon icon={Location01Icon} strokeWidth={1.9} className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
              <div>
                <p>{o.city}, {getCountry().name}</p>
                <p className="text-muted-foreground">Repère{NB}: exemple de repère indiqué par le client</p>
              </div>
            </CardContent>
          </Card>
        </div>
      </div>

      <Dialog open={cancelOpen} onOpenChange={setCancelOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Annuler la commande n°{NB}{o.id}{" "}?</DialogTitle>
            <DialogDescription>
              {paidOnline ? "Le client sera remboursé et prévenu par SMS." : "Le client sera prévenu par SMS."} Les articles reviennent en stock.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild>
              <Button variant="outline">Garder la commande</Button>
            </DialogClose>
            <Button
              variant="destructive"
              onClick={() => {
                setStatus("annulee")
                if (paidOnline) setPayment("rembourse")
                setCancelOpen(false)
                toast.success("Commande annulée")
              }}
            >
              Annuler la commande
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
