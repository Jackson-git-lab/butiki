import { isLocale, locales, type Locale } from "@butiki/i18n"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { ToggleGroup, ToggleGroupItem } from "@butiki/ui/components/ui/toggle-group"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { countSmsSubscribers } from "../messages/messages-api"
import { CUSTOMER_TEMPLATES, MERCHANT_TEMPLATES, preview, smsParts, type Template } from "../messages/templates"
import { useCurrentShop } from "../products/use-shop"
import type { Shop } from "../settings/settings-api"
import { ROOT_DOMAIN } from "../share/share-links"
import { SHOP_WIZARD } from "./sign-up"

/** Ce que Butiki envoie, et l'audience des offres ; rien ne s'y désactive : ce sont les messages nécessaires. */
export function MessagesPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.messages" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-col gap-1">
        <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
        <p className="text-muted-foreground">{t("subtitle")}</p>
      </div>
      {shop.kind === "loading" && <Skeleton aria-label={t("loading")} className="h-64 w-full" />}
      {shop.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("error")}
        </p>
      )}
      {shop.kind === "no-shop" && (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      )}
      {shop.kind === "ready" && <ShopMessages shop={shop.shop} />}
    </div>
  )
}

function ShopMessages({ shop }: { shop: Shop }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.messages" })
  const [locale, setLocale] = useState<Locale>(isLocale(i18n.language) ? i18n.language : "fr")
  const slug = shop.slug!
  const address = `${slug}.${ROOT_DOMAIN}`
  const variables = {
    shopName: shop.name!,
    orderNumber: "1049",
    total: formatMoney(17000, shop.currency!).replace(/\s/g, " "),
    trackingUrl: `${address}/s/AbCdEfGh1234`,
    ordersUrl: `pro.${ROOT_DOMAIN}/commandes`,
    paymentsUrl: `pro.${ROOT_DOMAIN}/paiements`,
  }

  const list = (templates: readonly Template[], required: boolean) => (
    <ul className="flex flex-col divide-y divide-border/70">
      {templates.map((template) => (
        <li key={template} className="flex flex-col gap-2 py-4">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-sm font-medium">{t(`when.${template}`)}</span>
            {required && <Badge variant="neutral">{t("required")}</Badge>}
          </div>
          <Sms text={preview(template, locale, variables)} />
        </li>
      ))}
    </ul>
  )

  return (
    <>
      <ToggleGroup
        type="single"
        variant="outline"
        aria-label={t("language")}
        value={locale}
        onValueChange={(value) => isLocale(value) && setLocale(value)}
        className="self-start"
      >
        {locales.map((value) => (
          <ToggleGroupItem key={value} value={value} className="min-h-11 px-4">
            {t(`languages.${value}`)}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      <Card>
        <CardHeader>
          <CardTitle>{t("customers.title")}</CardTitle>
          <CardDescription>{t("customers.description")}</CardDescription>
        </CardHeader>
        <CardContent>{list(CUSTOMER_TEMPLATES, true)}</CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>{t("merchant.title")}</CardTitle>
          <CardDescription>{t("merchant.description")}</CardDescription>
        </CardHeader>
        <CardContent>{list(MERCHANT_TEMPLATES, false)}</CardContent>
      </Card>
      <Offers
        shopId={shop.id!}
        example={i18n.getFixedT(locale)("backoffice.messages.offers.example", {
          shop: shop.name!,
          link: `${address}/stop/AbCdEfGhIjKlMnOpQrStUv0123456789ab`,
        })}
      />
    </>
  )
}

function Offers({ shopId, example }: { shopId: string; example: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.messages" })
  const [subscribers, setSubscribers] = useState<number | "error">()

  useEffect(() => {
    let active = true
    countSmsSubscribers(shopId)
      .then((count) => active && setSubscribers(count))
      .catch(() => active && setSubscribers("error"))
    return () => {
      active = false
    }
  }, [shopId])

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("offers.title")}</CardTitle>
        <CardDescription>{t("offers.description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        {subscribers === "error" ? (
          <p role="alert" className="text-sm text-danger">
            {t("error")}
          </p>
        ) : (
          subscribers !== undefined && (
            <p className="text-sm font-medium">{t("offers.subscribers", { count: subscribers })}</p>
          )
        )}
        <p className="text-sm text-muted-foreground">{t("offers.unavailable")}</p>
        <div className="flex flex-col gap-2">
          <span className="text-sm font-medium">{t("offers.model")}</span>
          <Sms text={example} />
        </div>
      </CardContent>
    </Card>
  )
}

/** Un SMS tel qu'il part, avec sa longueur et ce qu'il coûte. */
function Sms({ text }: { text: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.messages" })
  return (
    <div className="flex flex-col gap-1">
      <p data-sms="" className="max-w-md rounded-2xl rounded-tl-md bg-muted px-3.5 py-2.5 text-sm break-words">
        {text}
      </p>
      <span className="text-xs text-muted-foreground">
        {t("sms", { count: text.length })} · {t("parts", { parts: smsParts(text) })}
      </span>
    </div>
  )
}
