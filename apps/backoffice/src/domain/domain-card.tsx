import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldDescription, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { useEffect, useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { ReauthDialog } from "../auth/reauth-dialog"
import {
  addDomain,
  checkDomain,
  domainFailure,
  loadDomains,
  removeDomain,
  setPrimaryDomain,
  type Domain,
  type DomainFailure,
  type Domains,
} from "./domain-api"

/** Domaine personnalisé : saisie, enregistrements DNS à créer, état de chacun et actions du propriétaire. */
export function DomainCard({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.domain" })
  const [domains, setDomains] = useState<Domains | null>(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [host, setHost] = useState("")
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<DomainFailure | null>(null)
  // Action à reprendre une fois l'identité confirmée.
  const [retry, setRetry] = useState<(() => Promise<Domains>) | null>(null)

  useEffect(() => {
    let active = true
    loadDomains(shopId)
      .then((value) => active && setDomains(value))
      .catch(() => active && setLoadFailed(true))
    return () => {
      active = false
    }
  }, [shopId])

  async function run(action: () => Promise<Domains>, done?: () => void) {
    setBusy(true)
    setFailure(null)
    try {
      setDomains(await action())
      done?.()
    } catch (error) {
      const message = domainFailure(error)
      if (message === "errors.reauthentication") setRetry(() => action)
      setFailure(message)
    }
    setBusy(false)
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (host.trim())
      void run(
        () => addDomain(shopId, host.trim()),
        () => setHost(""),
      )
  }

  const list = domains?.domains ?? []

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-4">
        {!domains && !loadFailed && <p className="text-sm text-muted-foreground">{t("loading")}</p>}
        {loadFailed && (
          <p role="alert" className="text-sm text-danger">
            {t("errors.generic")}
          </p>
        )}
        {domains && !domains.available && (
          <>
            <p className="text-sm">{t(list.length ? "lost" : "upsell")}</p>
            <Button asChild variant="ghost" className="min-h-11 px-0">
              <Link to="/offres">{t("seePlans")}</Link>
            </Button>
          </>
        )}
        {domains &&
          list.map((domain) => (
            <DomainItem
              key={domain.id}
              domain={domain}
              domains={domains}
              busy={busy}
              onCheck={() => void run(() => checkDomain(shopId, domain.id))}
              onPrimary={() => void run(() => setPrimaryDomain(shopId, domain.id))}
              onRemove={() => void run(() => removeDomain(shopId, domain.id))}
            />
          ))}
        {domains?.available && list.length < 2 && (
          <form onSubmit={submit} noValidate className="flex w-full flex-col items-start gap-3">
            <Field>
              <FieldLabel htmlFor="domain-host">{t("host")}</FieldLabel>
              <Input
                id="domain-host"
                className="min-h-11"
                inputMode="url"
                autoCapitalize="none"
                autoComplete="off"
                spellCheck={false}
                value={host}
                onChange={(event) => setHost(event.target.value)}
              />
              <FieldDescription>{t("hostHint")}</FieldDescription>
            </Field>
            <Button type="submit" variant="outline" className="min-h-11" disabled={busy || !host.trim()}>
              {t("add")}
            </Button>
          </form>
        )}
        {failure && (
          <p role="alert" className="text-sm text-danger">
            {t(failure)}
          </p>
        )}
        {list.length > 0 && <p className="text-sm text-muted-foreground">{t("notice")}</p>}
      </CardContent>
      {retry && (
        <ReauthDialog
          onVerified={() => {
            const action = retry
            setRetry(null)
            void run(action)
          }}
          onCancel={() => setRetry(null)}
        />
      )}
    </Card>
  )
}

type ItemProps = {
  domain: Domain
  domains: Domains
  busy: boolean
  onCheck: () => void
  onPrimary: () => void
  onRemove: () => void
}

function DomainItem({ domain, domains, busy, onCheck, onPrimary, onRemove }: ItemProps) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.domain" })
  const date = (value: string) => new Date(value).toLocaleDateString(i18n.language, { dateStyle: "long" })
  const served = domain.status === "ACTIVE" || domain.status === "FAILING"

  return (
    <section aria-label={domain.host} className="flex w-full min-w-0 flex-col gap-3 rounded-xl border p-3">
      <div className="flex flex-wrap items-center gap-2">
        <h3 className="text-sm font-medium break-all">{domain.host}</h3>
        <Badge variant={domain.status === "ACTIVE" ? "default" : "outline"}>{t(`status.${domain.status}`)}</Badge>
        {domain.primary && served && <Badge variant="secondary">{t("primary")}</Badge>}
      </div>
      {domain.status !== "ACTIVE" && <p className="text-sm text-muted-foreground">{t("instructions")}</p>}
      <Record
        title={t("records.ownership")}
        type="TXT"
        name={domain.txtName}
        value={domain.txtValue}
        verified={domain.ownershipVerified}
      />
      <Record
        title={t("records.routing")}
        type="CNAME"
        name={domain.host}
        value={domains.cnameTarget}
        verified={domain.routingVerified}
      />
      {domains.addresses.length > 0 && (
        <p className="text-[13px] break-all text-muted-foreground">
          {t("records.apex", { addresses: domains.addresses.join(", ") })}
        </p>
      )}
      {domain.problems.map((problem) => (
        <p key={problem} className="text-sm text-danger">
          {t(`problems.${problem}`)}
        </p>
      ))}
      {domain.disabledFrom && (
        <p className="text-sm text-danger">{t("disabledFrom", { date: date(domain.disabledFrom) })}</p>
      )}
      {domain.lastCheckedAt && (
        <p className="text-[13px] text-muted-foreground">{t("checkedAt", { date: date(domain.lastCheckedAt) })}</p>
      )}
      <div className="flex flex-wrap gap-2">
        {domains.available && (
          <Button type="button" variant="outline" className="min-h-11" disabled={busy} onClick={onCheck}>
            {t("check")}
          </Button>
        )}
        {domains.available && served && !domain.primary && (
          <Button type="button" variant="outline" className="min-h-11" disabled={busy} onClick={onPrimary}>
            {t("makePrimary")}
          </Button>
        )}
        <Button type="button" variant="ghost" className="min-h-11" disabled={busy} onClick={onRemove}>
          {t("remove")}
        </Button>
      </div>
    </section>
  )
}

type RecordProps = { title: string; type: string; name: string; value: string; verified?: boolean }

function Record({ title, type, name, value, verified }: RecordProps) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.domain.records" })
  const state = verified === undefined ? "unknown" : verified ? "ok" : "ko"
  return (
    <div className="flex min-w-0 flex-col gap-1">
      <p className="text-sm font-medium">
        {title} <span className="font-normal text-muted-foreground">({t(state)})</span>
      </p>
      <dl className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-3 text-[13px]">
        <dt className="text-muted-foreground">{t("type")}</dt>
        <dd>{type}</dd>
        <dt className="text-muted-foreground">{t("name")}</dt>
        <dd className="font-mono break-all select-all">{name}</dd>
        <dt className="text-muted-foreground">{t("value")}</dt>
        <dd className="font-mono break-all select-all">{value}</dd>
      </dl>
    </div>
  )
}
