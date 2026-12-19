import QRCode from "qrcode"
import { useEffect, useState } from "react"
import { cn } from "@butiki/ui/lib/utils"
import { OPTIONS } from "./qr-files"

/** QR code en SVG, généré dans le navigateur : l'adresse ne part vers aucun service. Correction d'erreur moyenne. */
export function QrCode({ value, label, className }: { value: string; label: string; className?: string }) {
  const [svg, setSvg] = useState("")
  useEffect(() => {
    let active = true
    void QRCode.toString(value, { ...OPTIONS, type: "svg" }).then((s) => active && setSvg(s))
    return () => {
      active = false
    }
  }, [value])
  return (
    <div
      role="img"
      aria-label={label}
      data-testid="qr-code"
      className={cn("bg-white [&>svg]:size-full", className)}
      dangerouslySetInnerHTML={{ __html: svg }}
    />
  )
}
