/*
 * Imprimés du commerçant : bon de livraison à coller sur le colis, et affiche avec QR code
 * pour le comptoir ou l'étal. Écran = aperçu ; l'impression ne garde que la feuille.
 */
import { useEffect, useState } from "react"
import QRCode from "qrcode"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowLeft01Icon, PrinterIcon } from "@hugeicons/core-free-icons"

import "../storefront/storefront.css"
import { Button } from "../../src/components/ui/button"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { cn, formatFCFA } from "../../src/lib/utils"
import { intlPhone } from "../../src/lib/countries"
import { orders } from "../data"
import { useProto } from "../store"

const NB = " "

/** QR code en SVG (correction d'erreur moyenne, lisible même froissé). */
export function QR({ value, className, label }: { value: string; className?: string; label: string }) {
  const [svg, setSvg] = useState("")
  useEffect(() => {
    void QRCode.toString(value, { type: "svg", margin: 0, errorCorrectionLevel: "M", color: { dark: "#1d1d1f", light: "#ffffff" } }).then(setSvg)
  }, [value])
  return <div role="img" aria-label={label} className={cn("bg-white [&>svg]:size-full", className)} dangerouslySetInnerHTML={{ __html: svg }} />
}

function PrintBar({ back, title, children }: { back: string; title: string; children?: React.ReactNode }) {
  return (
    <header className="sticky top-0 z-10 border-b border-border/60 bg-background/90 backdrop-blur-xl print:hidden">
      <div className="mx-auto flex max-w-3xl flex-wrap items-center gap-3 px-4 py-3">
        <Button asChild variant="ghost" size="sm">
          <a href={back}>
            <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
            Retour
          </a>
        </Button>
        <h1 className="min-w-0 flex-1 truncate font-semibold">{title}</h1>
        {children}
        <Button onClick={() => window.print()}>
          <HugeiconsIcon icon={PrinterIcon} strokeWidth={2} />
          Imprimer
        </Button>
      </div>
    </header>
  )
}

/* ------------------------------- Bon de livraison ------------------------------- */

export function DeliverySlipPage({ id }: { id: string }) {
  const proto = useProto()
  const o = orders.find((x) => x.id === id)
  if (!o) return <p className="p-10 text-center">Commande introuvable.</p>
  const cod = o.method === "À la livraison" && o.payment !== "reussi"
  const track = `https://exemple.butiki.ci/s/${o.id}`
  return (
    <div className="min-h-svh bg-muted/50 print:bg-white">
      <style>{`@media print { @page { size: A6; margin: 6mm } }`}</style>
      <PrintBar back={`#/commandes/${o.id}`} title={`Bon de livraison, commande n°${NB}${o.id}`} />
      <main>
      <p className="mx-auto max-w-3xl px-4 pt-4 text-sm text-muted-foreground print:hidden">
        Format A6, à coller sur le colis ou à remettre au livreur. Fonctionne aussi sur une imprimante de tickets.
      </p>
      <article className="mx-auto my-6 flex w-[105mm] max-w-full flex-col gap-3 bg-white p-5 text-[#1d1d1f] shadow-pop print:my-0 print:w-full print:p-0 print:shadow-none">
        <div className="flex items-start justify-between gap-3 border-b-2 border-[#1d1d1f] pb-2">
          <div>
            <p className="text-[15px] font-bold">{proto.shopName}</p>
            <p className="text-[11px]">{intlPhone(proto.legal?.phone ?? "0700000000")}</p>
          </div>
          <p className="text-right text-[22px] leading-none font-bold tabular">n°{NB}{o.id}</p>
        </div>
        <div className="flex flex-col gap-0.5">
          <p className="text-[10px] font-semibold uppercase">Livrer à</p>
          <p className="text-[18px] leading-tight font-bold">{o.customer}</p>
          <p className="text-[16px] font-semibold tabular">{intlPhone(o.phone)}</p>
          <p className="text-[13px]">{o.city}</p>
          <p className="text-[12px]">Repère{NB}: exemple de repère indiqué par le client</p>
        </div>
        <ul className="flex flex-col gap-0.5 border-y border-dashed border-[#1d1d1f]/40 py-2 text-[12px]">
          {o.lines.map((l) => (
            <li key={l.productId + l.variant} className="flex justify-between gap-2">
              <span>
                {l.qty} × {l.name}
                {l.variant ? `, ${l.variant}` : ""}
              </span>
            </li>
          ))}
        </ul>
        <div className="flex items-end justify-between gap-3">
          <div className={cn("flex flex-col rounded-md px-3 py-2", cod ? "border-2 border-[#1d1d1f]" : "bg-[#f2f2f2]")}>
            <span className="text-[10px] font-semibold uppercase">{cod ? "À encaisser" : "Déjà payé"}</span>
            <span className="text-[22px] leading-tight font-bold tabular">{cod ? formatFCFA(o.total) : o.method}</span>
          </div>
          <div className="flex flex-col items-center gap-1">
            <QR value={track} label="QR code du suivi de commande" className="size-[26mm]" />
            <span className="text-[9px]">Suivi de la commande</span>
          </div>
        </div>
        <p className="text-[9px] leading-snug text-[#555]">Le client a reçu l’accusé de réception par SMS. Le livreur appelle avant de passer.</p>
      </article>
      </main>
    </div>
  )
}

/* ------------------------------- Affiche QR ------------------------------- */

export function PosterPage() {
  const proto = useProto()
  const [tone, setTone] = useState<"clair" | "sombre">("clair")
  const url = proto.published ? "https://exemple.butiki.ci" : "https://exemple.butiki.ci"
  const methods = [proto.wave.connected && "Wave", proto.card.connected && "Carte Visa", proto.cod && "À la livraison"].filter(Boolean) as string[]
  const dark = tone === "sombre"
  return (
    <div className="min-h-svh bg-muted/50 print:bg-white">
      <style>{`@media print { @page { size: A4; margin: 0 } }`}</style>
      <PrintBar back="#/marketing" title={"Affiche «\u00a0Scannez pour commander\u00a0»"}>
        <RadioGroup value={tone} onValueChange={(v) => setTone(v as typeof tone)} className="flex gap-3" aria-label="Couleur de l’affiche">
          {(["clair", "sombre"] as const).map((t) => (
            <Label key={t} htmlFor={`tone-${t}`} className="flex min-h-11 items-center gap-2 font-normal">
              <RadioGroupItem id={`tone-${t}`} value={t} />
              {t === "clair" ? "Claire" : "Sombre"}
            </Label>
          ))}
        </RadioGroup>
      </PrintBar>
      <main className="sf" data-template={proto.template}>
        <article
          className={cn("mx-auto my-6 flex aspect-[210/297] w-[min(210mm,92vw)] flex-col items-center justify-between p-[9%] text-center shadow-pop print:my-0 print:h-[297mm] print:w-[210mm] print:shadow-none", dark ? "text-white" : "bg-white text-[#1d1d1f]")}
          style={dark ? { background: `linear-gradient(160deg, ${proto.shopColor}, #141414)` } : undefined}
        >
          <div className="flex flex-col items-center gap-[0.5em]" style={{ fontSize: "min(2.2vw, 9.5px)" }}>
            <p className="sf-display text-[4.4em] leading-none">{proto.shopName}</p>
            <p className="max-w-[36em] text-[1.6em] opacity-80">{proto.tagline}</p>
          </div>
          <div className="flex flex-col items-center gap-[1.2em]" style={{ fontSize: "min(2.2vw, 9.5px)" }}>
            <p className="sf-display text-[5.6em] leading-[1]">Scannez pour commander</p>
            <div className={cn("rounded-[2em] p-[1.6em]", dark ? "bg-white" : "bg-white shadow-[0_0_0_2px_#1d1d1f]")}>
              <QR value={url} label={`QR code vers ${url}`} className="size-[24em]" />
            </div>
            <p className="text-[2em] font-semibold tabular">exemple.butiki.ci</p>
          </div>
          <div className="flex flex-col items-center gap-[0.6em]" style={{ fontSize: "min(2.2vw, 9.5px)" }}>
            {methods.length > 0 && <p className="text-[1.8em]">Paiement{NB}: {methods.join(", ")}</p>}
            <p className="text-[1.5em] opacity-75">Ouvrez l’appareil photo de votre téléphone et visez le carré.</p>
          </div>
        </article>
      </main>
    </div>
  )
}
