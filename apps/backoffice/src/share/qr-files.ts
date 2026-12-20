import QRCode from "qrcode"

export const OPTIONS = { errorCorrectionLevel: "M" as const, margin: 0, color: { dark: "#1d1d1f", light: "#ffffff" } }

function save(href: string, filename: string) {
  const link = document.createElement("a")
  link.href = href
  link.download = filename
  link.click()
}

/** Télécharge le QR code en SVG (impression en grand, logiciels de dessin). */
export async function downloadQrSvg(value: string, filename: string) {
  const svg = await QRCode.toString(value, { ...OPTIONS, type: "svg", margin: 2 })
  save(`data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`, filename)
}

/** Télécharge le QR code en PNG de 1 024 px (statut WhatsApp, document Word). */
export async function downloadQrPng(value: string, filename: string) {
  save(await QRCode.toDataURL(value, { ...OPTIONS, margin: 2, width: 1024 }), filename)
}

/** Texte lisible (noir ou blanc) sur une couleur de boutique `#rrggbb`, selon sa luminance. */
export function readableOn(hex: string): "#ffffff" | "#1d1d1f" {
  const m = /^#?([0-9a-f]{6})$/i.exec(hex)
  if (!m) return "#1d1d1f"
  const [r, g, b] = [0, 2, 4].map((i) => {
    const c = parseInt(m[1]!.slice(i, i + 2), 16) / 255
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  })
  const luminance = 0.2126 * r! + 0.7152 * g! + 0.0722 * b!
  return luminance > 0.179 ? "#1d1d1f" : "#ffffff"
}
