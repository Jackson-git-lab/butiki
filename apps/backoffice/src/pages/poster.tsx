import { Button } from "@butiki/ui/components/ui/button"
import { Label } from "@butiki/ui/components/ui/label"
import { RadioGroup, RadioGroupItem } from "@butiki/ui/components/ui/radio-group"
import { ArrowLeft01Icon, Download04Icon, PrinterIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { useCurrentShop } from "../products/use-shop"
import { QrCode } from "../share/qr"
import { downloadQrPng, downloadQrSvg, readableOn } from "../share/qr-files"
import { shopUrl, withCampaign } from "../share/share-links"

const SIZES = ["A4", "A5"] as const
type Size = (typeof SIZES)[number]
const DEFAULT_COLOR = "#1d1d1f"

/**
 * Affiche à imprimer (A4 ou A5) : nom, logo et couleur de la boutique, invitation et QR code vers la boutique.
 * Pleine page, sans l'en-tête du back-office ; la barre d'outils disparaît à l'impression (variantes `print:`).
 * Tailles en `cqw` (largeur de la feuille) : la mise en page est la même en A4 et en A5.
 */
export function PosterPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.share" })
  const shop = useCurrentShop()
  const [size, setSize] = useState<Size>("A4")

  if (shop.kind === "error")
    return (
      <p role="alert" className="p-10 text-center text-danger">
        {t("errors.generic")}
      </p>
    )
  if (shop.kind !== "ready") return <p className="p-10 text-center text-muted-foreground">{t("loading")}</p>

  const { name = "", slug = "", theme } = shop.shop
  const url = withCampaign(shopUrl(slug), "affiche")
  const color = /^#[0-9a-f]{6}$/i.test(theme?.primaryColor ?? "") ? theme!.primaryColor! : DEFAULT_COLOR
  const ink = readableOn(color)
  const address = shopUrl(slug).replace(/^https?:\/\//, "")
  const filename = `${slug}-qr`

  return (
    <div className="min-h-svh bg-muted/50 print:bg-white">
      <style>{`@media print { @page { size: ${size}; margin: 0 } }`}</style>
      <div className="flex flex-wrap items-center gap-3 border-b border-border/70 bg-card px-4 py-3 print:hidden">
        <Button asChild variant="ghost">
          <Link to="/partager">
            <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
            {t("poster.back")}
          </Link>
        </Button>
        <h1 className="flex-1 text-base font-semibold">{t("poster.title")}</h1>
        <RadioGroup
          value={size}
          onValueChange={(v) => setSize(v as Size)}
          className="flex gap-3"
          aria-label={t("poster.size")}
        >
          {SIZES.map((s) => (
            <Label key={s} htmlFor={`size-${s}`} className="flex min-h-11 items-center gap-2 font-normal">
              <RadioGroupItem id={`size-${s}`} value={s} />
              {s}
            </Label>
          ))}
        </RadioGroup>
        <Button variant="outline" onClick={() => void downloadQrPng(url, `${filename}.png`)}>
          <HugeiconsIcon icon={Download04Icon} strokeWidth={2} />
          {t("poster.png")}
        </Button>
        <Button variant="outline" onClick={() => void downloadQrSvg(url, `${filename}.svg`)}>
          <HugeiconsIcon icon={Download04Icon} strokeWidth={2} />
          {t("poster.svg")}
        </Button>
        <Button onClick={() => window.print()}>
          <HugeiconsIcon icon={PrinterIcon} strokeWidth={2} />
          {t("poster.print")}
        </Button>
      </div>
      <main>
        <p className="mx-auto max-w-3xl px-4 pt-4 text-sm text-muted-foreground print:hidden">{t("poster.hint")}</p>
        <article
          aria-label={t("poster.title")}
          data-testid="poster"
          data-size={size}
          style={{ containerType: "inline-size", aspectRatio: size === "A4" ? "210 / 297" : "148 / 210" }}
          className={`mx-auto my-6 flex w-[min(var(--poster-width),92vw)] flex-col overflow-hidden bg-white text-center text-[#1d1d1f] shadow-pop print:my-0 print:h-[var(--poster-height)] print:w-[var(--poster-width)] print:shadow-none ${
            size === "A4"
              ? "[--poster-height:297mm] [--poster-width:210mm]"
              : "[--poster-height:210mm] [--poster-width:148mm]"
          }`}
        >
          <header
            className="flex flex-col items-center gap-[2cqw] px-[8cqw] py-[6cqw]"
            style={{ background: color, color: ink }}
          >
            {theme?.logoUrl && (
              <img
                src={theme.logoUrl}
                alt=""
                className="size-[16cqw] rounded-[3cqw] bg-white object-contain p-[1cqw]"
              />
            )}
            <p className="text-[8cqw] leading-tight font-bold text-balance">{name}</p>
            {theme?.tagline && <p className="text-[3.4cqw] opacity-90">{theme.tagline}</p>}
          </header>
          <div className="flex flex-1 flex-col items-center justify-center gap-[3cqw] px-[8cqw]">
            <p className="text-[7cqw] leading-tight font-bold text-balance">{t("poster.invite")}</p>
            <div className="rounded-[3cqw] border-[0.6cqw] p-[3cqw]" style={{ borderColor: color }}>
              <QrCode value={url} label={t("poster.qrLabel", { address })} className="size-[44cqw]" />
            </div>
            <p className="text-[4cqw] font-semibold break-all">{address}</p>
          </div>
          <p className="px-[8cqw] pb-[6cqw] text-[3.2cqw] text-[#555]">{t("poster.how")}</p>
        </article>
      </main>
    </div>
  )
}
