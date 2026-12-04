/*
 * Partage : aperçu du lien tel que WhatsApp l'affiche, et image prête pour un statut WhatsApp
 * (1080 × 1920), composée dans le style du modèle de la boutique.
 */
import { useEffect, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Copy01Icon, Download04Icon, WhatsappIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { formatFCFA } from "../../src/lib/utils"
import type { ExampleProduct } from "../data"
import { useProto } from "../store"

const NB = " "
export const SHOP_HOST = "exemple.butiki.ci"

/** Ce que WhatsApp montre quand on colle le lien (balises og:title, og:description, og:image). */
export function LinkPreview({ image, title, text, url }: { image: string; title: string; text: string; url: string }) {
  return (
    <figure className="flex flex-col gap-1.5">
      <div className="max-w-[320px] self-end overflow-hidden rounded-2xl rounded-br-md bg-[#d9fdd3] p-1 text-[#111b21] shadow-sm dark:bg-[#005c4b] dark:text-[#e9edef]">
        <div className="overflow-hidden rounded-xl bg-black/[0.05] dark:bg-black/20">
          <img src={image} alt="" className="aspect-[1.91/1] w-full object-cover" />
          <div className="flex flex-col gap-0.5 px-3 py-2">
            <span className="line-clamp-1 text-[13px] font-semibold">{title}</span>
            <span className="line-clamp-2 text-[12px] opacity-75">{text}</span>
            <span className="text-[11px] opacity-60">{url.replace(/^https?:\/\//, "").split("/")[0]}</span>
          </div>
        </div>
        <p className="px-2 pt-1.5 pb-1 text-[13px] break-all text-[#027eb5] dark:text-[#53bdeb]">{url}</p>
      </div>
      <figcaption className="self-end text-xs text-muted-foreground">Aperçu dans WhatsApp</figcaption>
    </figure>
  )
}

/** Dessine l'image de statut sur un canvas, avec la police du modèle choisi. */
function useStatusImage(p: ExampleProduct | null) {
  const { shopName, shopColor, template } = useProto()
  // Ref par état : le canvas apparaît dans la fenêtre après le premier rendu.
  const [c, ref] = useState<HTMLCanvasElement | null>(null)
  const [ready, setReady] = useState(false)
  useEffect(() => {
    if (!p || !c) return
    setReady(false)
    const ctx = c.getContext("2d")!
    const W = 1080
    const H = 1920
    const font = template === "mode" ? "'Bodoni Moda Variable', serif" : template === "alimentation" ? "'Bricolage Grotesque Variable', sans-serif" : "'Manrope Variable', sans-serif"
    const img = new Image()
    img.onload = async () => {
      try {
        await document.fonts.load(`600 80px ${font}`)
      } catch {
        /* police indisponible : repli système */
      }
      ctx.fillStyle = "#f4f1ec"
      ctx.fillRect(0, 0, W, H)
      // Photo carrée en haut, coins arrondis
      const pad = 72
      const size = W - pad * 2
      ctx.save()
      ctx.beginPath()
      ctx.roundRect(pad, 200, size, size, template === "mode" ? 4 : 48)
      ctx.clip()
      ctx.drawImage(img, pad, 200, size, size)
      ctx.restore()
      ctx.fillStyle = "#1d1d1f"
      ctx.textAlign = "center"
      ctx.font = `600 54px ${font}`
      ctx.fillText(shopName, W / 2, 130)
      ctx.font = `600 86px ${font}`
      const words = p.name.split(" ")
      const lines: string[] = []
      let cur = ""
      for (const w of words) {
        const t = cur ? `${cur} ${w}` : w
        if (ctx.measureText(t).width > W - 160 && cur) {
          lines.push(cur)
          cur = w
        } else cur = t
      }
      lines.push(cur)
      lines.slice(0, 2).forEach((l, i) => ctx.fillText(l, W / 2, 200 + size + 150 + i * 100))
      const y = 200 + size + 150 + Math.min(lines.length, 2) * 100 + 40
      ctx.font = `700 72px system-ui, sans-serif`
      ctx.fillStyle = shopColor
      ctx.fillText(formatFCFA(p.price).replace(/ | /g, " "), W / 2, y)
      ctx.fillStyle = "#1d1d1f"
      ctx.beginPath()
      ctx.roundRect(W / 2 - 300, H - 260, 600, 120, 60)
      ctx.fill()
      ctx.fillStyle = "#ffffff"
      ctx.font = `600 46px system-ui, sans-serif`
      ctx.fillText(SHOP_HOST, W / 2, H - 185)
      setReady(true)
    }
    img.src = p.images[0]?.src ?? ""
  }, [p, c, shopName, shopColor, template])
  const download = () => {
    if (!c || !p) return
    const a = document.createElement("a")
    a.download = `statut-${p.id}.png`
    a.href = c.toDataURL("image/png")
    a.click()
    toast.success("Image enregistrée", { description: "Publiez-la dans votre statut WhatsApp, avec le lien en légende." })
  }
  return { ref, ready, download }
}

export function ShareProductDialog({ product, onClose }: { product: ExampleProduct | null; onClose: () => void }) {
  const { shopName } = useProto()
  const status = useStatusImage(product)
  if (!product) return null
  const url = `https://${SHOP_HOST}/p/${product.id}`
  const msg = `${product.name}, ${formatFCFA(product.price)}${NB}: ${url}`
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[92svh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>Partager «{NB}{product.name}{NB}»</DialogTitle>
          <DialogDescription>Le lien ouvre la page du produit. L’image est faite pour un statut WhatsApp.</DialogDescription>
        </DialogHeader>
        <div className="grid gap-6 sm:grid-cols-[minmax(0,1fr)_200px]">
          <div className="flex flex-col gap-4">
            <LinkPreview image={product.images[0]?.src ?? ""} title={`${product.name}, ${formatFCFA(product.price)}`} text={`${shopName}. Paiement Wave, carte ou à la livraison.`} url={url} />
            <div className="flex flex-wrap gap-2">
              <Button asChild>
                <a href={`https://wa.me/?text=${encodeURIComponent(msg)}`} target="_blank" rel="noreferrer">
                  <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                  Envoyer sur WhatsApp
                </a>
              </Button>
              <Button
                variant="outline"
                onClick={() => {
                  void navigator.clipboard?.writeText(url)
                  toast.success("Lien copié")
                }}
              >
                <HugeiconsIcon icon={Copy01Icon} strokeWidth={2} />
                Copier le lien
              </Button>
            </div>
          </div>
          <div className="flex flex-col items-center gap-2">
            <canvas ref={status.ref} width={1080} height={1920} className="aspect-[9/16] w-full rounded-xl bg-muted shadow-card" aria-label={`Image de statut pour ${product.name}`} role="img" />
            <Button variant="outline" size="sm" className="w-full" disabled={!status.ready} onClick={status.download}>
              <HugeiconsIcon icon={Download04Icon} strokeWidth={2} />
              Enregistrer l’image
            </Button>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  )
}
