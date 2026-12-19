import { Button } from "@butiki/ui/components/ui/button"
import {
  Copy01Icon,
  Facebook01Icon,
  Message01Icon,
  Share08Icon,
  Tick02Icon,
  WhatsappIcon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { canNativeShare, copyText, shareLink, withCampaign } from "./share-links"

/**
 * Copier le lien et le partager : WhatsApp, Facebook, SMS, plus la boîte de partage du téléphone quand elle existe.
 * `name` nomme l'élément partagé (la boutique ou un produit) pour les lecteurs d'écran.
 */
export function ShareActions({ name, url, message }: { name: string; url: string; message: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.share" })
  const [copied, setCopied] = useState(false)
  const [failed, setFailed] = useState(false)

  async function copy() {
    const ok = await copyText(url)
    setCopied(ok)
    setFailed(!ok)
    if (ok) setTimeout(() => setCopied(false), 2500)
  }

  const channels = [
    { channel: "whatsapp", icon: WhatsappIcon },
    { channel: "facebook", icon: Facebook01Icon },
    { channel: "sms", icon: Message01Icon },
  ] as const

  return (
    <div className="flex flex-wrap items-center gap-2">
      <Button variant="outline" onClick={copy} aria-label={t("copyFor", { name })}>
        <HugeiconsIcon icon={copied ? Tick02Icon : Copy01Icon} strokeWidth={2} />
        {copied ? t("copied") : t("copy")}
      </Button>
      {channels.map(({ channel, icon }) => (
        <Button key={channel} asChild variant="outline">
          <a
            href={shareLink(channel, message, url)}
            target="_blank"
            rel="noreferrer"
            aria-label={t(`channel.${channel}For`, { name })}
          >
            <HugeiconsIcon icon={icon} strokeWidth={2} />
            {t(`channel.${channel}`)}
          </a>
        </Button>
      ))}
      {canNativeShare() && (
        <Button
          variant="outline"
          aria-label={t("nativeFor", { name })}
          onClick={() =>
            void navigator
              .share({ title: name, text: message, url: withCampaign(url, "partage") })
              .catch(() => undefined)
          }
        >
          <HugeiconsIcon icon={Share08Icon} strokeWidth={2} />
          {t("native")}
        </Button>
      )}
      {failed && (
        <p role="alert" className="basis-full text-sm text-danger">
          {t("copyFailed")}
        </p>
      )}
    </div>
  )
}
