import { Alert02Icon, CheckmarkCircle02Icon, Download04Icon, FileAddIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Button } from "@butiki/ui/components/ui/button"
import { Card } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import {
  downloadTemplate,
  importProducts,
  MAX_IMPORT_BYTES,
  type ImportReport,
  type ImportResult,
  type TemplateResult,
} from "./import-api"

type Step =
  | { kind: "pick" }
  | { kind: "checking" }
  | { kind: "checked"; report: ImportReport }
  | { kind: "importing" }
  | { kind: "done"; report: ImportReport }

const ISSUES = [
  "required",
  "too-short",
  "too-long",
  "formula",
  "invalid-characters",
  "invalid-number",
  "not-positive",
  "too-many-decimals",
  "too-large",
  "negative",
  "option-mismatch",
  "too-many-options",
  "duplicate-sku",
  "duplicate-variant",
  "mixed-variants",
  "too-many-variants",
  "conflict",
  "extra-cells",
  "invalid",
  "variants-exist",
  "batch-failed",
  "image-ignored",
  "image-blocked",
  "image-too-large",
  "image-unreachable",
  "image-invalid",
  "image-limit",
  "stock-ignored",
  "product-skipped",
] as const
type IssueCode = (typeof ISSUES)[number]
const isIssue = (code: string | undefined): code is IssueCode => ISSUES.some((i) => i === code)
const COLUMNS = ["sku", "name", "description", "price", "stock", "category", "option", "value", "image"] as const
type ColumnKey = (typeof COLUMNS)[number]
const isColumn = (key: string | undefined): key is ColumnKey => COLUMNS.some((c) => c === key)
const PROBLEMS = [
  "import.missing-columns",
  "import.duplicate-column",
  "import.invalid-encoding",
  "import.too-many-rows",
  "import.too-many-columns",
  "import.cell-too-long",
  "import.malformed",
  "import.empty",
  "import.too-large",
  "catalog.quota-reached",
  "plan.feature-unavailable",
] as const
type ProblemCode = (typeof PROBLEMS)[number]
const isProblem = (code: string): code is ProblemCode => PROBLEMS.some((p) => p === code)

/** Écran d'import : modèle, choix du fichier, simulation avec ses erreurs, confirmation, résultat. */
export function ProductImport({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.productImport" })
  const [access, setAccess] = useState<TemplateResult | null>(null)

  useEffect(() => {
    let active = true
    downloadTemplate(shopId).then((result) => active && setAccess(result))
    return () => {
      active = false
    }
  }, [shopId])

  if (access === null) {
    return (
      <div role="status" aria-busy="true" aria-label={t("loading")} className="flex flex-col gap-3">
        <Skeleton className="h-28 rounded-xl" />
        <Skeleton className="h-40 rounded-xl" />
      </div>
    )
  }
  if (access.kind === "plan") {
    return (
      <Card className="items-start gap-3 px-6 py-8">
        <h2 className="text-lg font-semibold">{t("blocked.title")}</h2>
        <p className="max-w-prose text-sm text-muted-foreground">{t("blocked.description")}</p>
        <Button asChild>
          <Link to="/offres">{t("blocked.action")}</Link>
        </Button>
      </Card>
    )
  }
  if (access.kind === "forbidden") {
    return (
      <p role="alert" className="text-sm text-muted-foreground">
        {t("ownerOnly")}
      </p>
    )
  }
  if (access.kind === "error") {
    return (
      <p role="alert" className="text-danger">
        {t("errors.generic")}
      </p>
    )
  }
  return <Importer shopId={shopId} template={access.blob} />
}

function Importer({ shopId, template }: { shopId: string; template: Blob }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.productImport" })
  const [file, setFile] = useState<File | null>(null)
  const [step, setStep] = useState<Step>({ kind: "pick" })
  const [problem, setProblem] = useState<string | null>(null)
  const input = useRef<HTMLInputElement>(null)
  const status = useRef<HTMLDivElement>(null)

  function choose(chosen: File | undefined) {
    setProblem(null)
    setStep({ kind: "pick" })
    if (!chosen) return setFile(null)
    if (chosen.size > MAX_IMPORT_BYTES) {
      setFile(null)
      return setProblem(t("errors.import.too-large"))
    }
    setFile(chosen)
  }

  function describe(result: Exclude<ImportResult, { kind: "ok" }>) {
    if (result.kind === "offline") return t("errors.offline")
    if (result.kind === "problem" && isProblem(result.code)) {
      const d = result.details
      return t(`errors.${result.code}`, {
        columns: Array.isArray(d.columns)
          ? d.columns.map((c) => (isColumn(String(c)) ? t(`columns.${String(c) as ColumnKey}`) : String(c))).join(", ")
          : "",
        maxRows: d.maxRows ?? 2000,
        maxColumns: d.maxColumns ?? 30,
        line: d.line ?? "",
        remaining: d.remaining ?? 0,
        requested: d.requested ?? 0,
      })
    }
    return t("errors.generic")
  }

  async function run(dryRun: boolean) {
    if (!file) return
    setProblem(null)
    setStep({ kind: dryRun ? "checking" : "importing" })
    const result = await importProducts(shopId, file, dryRun)
    if (result.kind === "ok") {
      setStep(dryRun ? { kind: "checked", report: result.report } : { kind: "done", report: result.report })
    } else {
      setProblem(describe(result))
      setStep({ kind: "pick" })
    }
    // L'annonce du résultat est lue par le lecteur d'écran : le focus y va.
    requestAnimationFrame(() => status.current?.focus())
  }

  const busy = step.kind === "checking" || step.kind === "importing"
  const importable = step.kind === "checked" ? (step.report.created ?? 0) + (step.report.updated ?? 0) : 0

  return (
    <div className="flex flex-col gap-5">
      {step.kind !== "done" && (
        <>
          <Card className="gap-3 px-6 py-5">
            <h2 className="text-lg font-semibold">{t("step1.title")}</h2>
            <p className="text-sm text-muted-foreground">{t("step1.description")}</p>
            <Button type="button" variant="outline" className="self-start" onClick={() => saveTemplate(template)}>
              <HugeiconsIcon icon={Download04Icon} strokeWidth={2} />
              {t("step1.download")}
            </Button>
          </Card>

          <Card className="gap-3 px-6 py-5">
            <h2 className="text-lg font-semibold">{t("step2.title")}</h2>
            <p id="import-hint" className="text-sm text-muted-foreground">
              {t("step2.hint")}
            </p>
            <input
              ref={input}
              id="import-file"
              type="file"
              accept=".csv,text/csv"
              className="hidden"
              tabIndex={-1}
              aria-hidden
              disabled={busy}
              onChange={(e) => choose(e.target.files?.[0])}
            />
            <div className="flex flex-wrap items-center gap-3">
              <Button
                type="button"
                variant="outline"
                disabled={busy}
                aria-describedby="import-hint"
                onClick={() => input.current?.click()}
              >
                <HugeiconsIcon icon={FileAddIcon} strokeWidth={2} />
                {file ? t("step2.change") : t("step2.choose")}
              </Button>
              {file && <span className="text-sm">{t("step2.selected", { name: file.name })}</span>}
            </div>
            {problem && (
              <p role="alert" className="text-sm text-danger">
                {problem}
              </p>
            )}
            <Button type="button" className="self-start" disabled={!file || busy} onClick={() => run(true)}>
              {step.kind === "checking" ? t("step2.checking") : t("step2.check")}
            </Button>
          </Card>
        </>
      )}

      <div ref={status} tabIndex={-1} aria-live="polite" className="outline-none">
        {step.kind === "importing" && <p className="text-sm text-muted-foreground">{t("importing")}</p>}
        {step.kind === "checked" && <Report report={step.report} mode="check" />}
        {step.kind === "done" && <Report report={step.report} mode="done" />}
      </div>

      {step.kind === "checked" && (
        <div className="flex flex-col items-start gap-2">
          {importable > 0 ? (
            <>
              <Button type="button" onClick={() => run(false)}>
                {t("confirm", { count: importable })}
              </Button>
              {(step.report.failed ?? 0) > 0 && <p className="text-sm text-muted-foreground">{t("confirmHint")}</p>}
            </>
          ) : (
            <p className="text-sm text-muted-foreground">{t("nothing")}</p>
          )}
        </div>
      )}
      {step.kind === "done" && (
        <div className="flex flex-wrap gap-3">
          <Button asChild>
            <Link to="/produits">{t("done.products")}</Link>
          </Button>
          <Button
            type="button"
            variant="outline"
            onClick={() => {
              setFile(null)
              setStep({ kind: "pick" })
            }}
          >
            {t("done.again")}
          </Button>
        </div>
      )}
    </div>
  )
}

type StatKey = "toCreate" | "toUpdate" | "created" | "updated" | "unchanged" | "failed" | "skipped"

function Report({ report, mode }: { report: ImportReport; mode: "check" | "done" }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.productImport" })
  const failed = report.failed ?? 0
  const rows = (report.lines ?? []).filter((l) => (l.errors?.length ?? 0) > 0 || (l.warnings?.length ?? 0) > 0)
  const stats: [StatKey, number | undefined][] = [
    [mode === "check" ? "toCreate" : "created", report.created],
    [mode === "check" ? "toUpdate" : "updated", report.updated],
    ["unchanged", report.unchanged],
    ["failed", report.failed],
    ["skipped", report.skipped],
  ]
  return (
    <Card className="gap-4 px-6 py-5">
      <h2 className="flex items-center gap-2 text-lg font-semibold">
        <HugeiconsIcon
          icon={failed > 0 ? Alert02Icon : CheckmarkCircle02Icon}
          strokeWidth={2}
          className={failed > 0 ? "size-5 text-warning" : "size-5 text-success"}
          aria-hidden
        />
        {mode === "done" ? t("done.title") : t("report.title")}
      </h2>
      <p className={failed > 0 ? "text-sm font-medium" : "text-sm"}>
        {failed > 0 ? t("report.errors", { count: failed }) : t("report.ok")}
      </p>
      <dl className="grid grid-cols-2 gap-3 sm:grid-cols-5">
        {stats.map(([key, value]) => (
          <div key={key} className="flex flex-col">
            <dt className="text-xs text-muted-foreground">{t(`stats.${key}`)}</dt>
            <dd className="text-xl font-semibold tabular-nums">{value ?? 0}</dd>
          </div>
        ))}
      </dl>
      {(report.categoriesCreated?.length ?? 0) > 0 && (
        <p className="text-sm">{t("report.categories", { names: report.categoriesCreated!.join(", ") })}</p>
      )}
      {rows.length > 0 && (
        <Table>
          <caption className="sr-only">{t("table.caption")}</caption>
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead scope="col">{t("table.line")}</TableHead>
              <TableHead scope="col">{t("table.column")}</TableHead>
              <TableHead scope="col">{t("table.problem")}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {rows.flatMap((line) => [
              ...(line.errors ?? []).map((issue, i) => (
                <IssueRow key={`${line.line}-e${i}`} line={line.line} sku={line.sku} issue={issue} warning={false} />
              )),
              ...(line.warnings ?? []).map((issue, i) => (
                <IssueRow key={`${line.line}-w${i}`} line={line.line} sku={line.sku} issue={issue} warning />
              )),
            ])}
          </TableBody>
        </Table>
      )}
    </Card>
  )
}

function IssueRow({
  line,
  sku,
  issue,
  warning,
}: {
  line?: number
  sku?: string
  issue: { column?: string; code?: string; message?: string }
  warning: boolean
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.productImport" })
  const column = isColumn(issue.column) ? t(`columns.${issue.column}`) : t("columns.line")
  const text = isIssue(issue.code) ? t(`issues.${issue.code}`) : (issue.message ?? t("issues.unknown"))
  return (
    <TableRow>
      <TableCell className="tabular-nums">
        {line}
        {sku && <span className="block text-xs text-muted-foreground">{sku}</span>}
      </TableCell>
      <TableCell>{column}</TableCell>
      <TableCell className="whitespace-normal">
        {warning && <span className="font-medium">{t("table.warning")} </span>}
        {text}
      </TableCell>
    </TableRow>
  )
}

/** Remet le modèle au navigateur comme un téléchargement ordinaire. */
function saveTemplate(blob: Blob) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement("a")
  link.href = url
  link.download = "modele-import-produits.csv"
  link.click()
  URL.revokeObjectURL(url)
}
