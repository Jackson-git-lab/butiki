import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Domains = components["schemas"]["DomainsResponse"]
export type Domain = components["schemas"]["CustomDomainResponse"]

export type DomainFailure =
  | "errors.generic"
  | "errors.invalid"
  | "errors.alreadyAdded"
  | "errors.limit"
  | "errors.notActive"
  | "errors.tooOften"
  | "errors.plan"
  | "errors.closed"
  | "errors.reauthentication"

const FAILURES: Record<string, DomainFailure> = {
  "domain.invalid": "errors.invalid",
  "domain.already-added": "errors.alreadyAdded",
  "domain.limit-reached": "errors.limit",
  "domain.not-active": "errors.notActive",
  "domain.check-too-often": "errors.tooOften",
  "plan.feature-unavailable": "errors.plan",
  "shop.closed": "errors.closed",
  "auth.reauthentication-required": "errors.reauthentication",
}

export function domainFailure(error: unknown): DomainFailure {
  const failure = error instanceof AuthError && error.failure.kind === "problem" ? error.failure : null
  return FAILURES[failure?.code ?? ""] ?? "errors.generic"
}

export function loadDomains(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/domains", { params: { path: { shopId } } })))
}

export function addDomain(shopId: string, host: string) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/domains", { params: { path: { shopId } }, body: { host } })),
  )
}

export function checkDomain(shopId: string, domainId: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/domains/{domainId}/check", { params: { path: { shopId, domainId } } }),
    ),
  )
}

export function setPrimaryDomain(shopId: string, domainId: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/domains/{domainId}/primary", { params: { path: { shopId, domainId } } }),
    ),
  )
}

export function removeDomain(shopId: string, domainId: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/domains/{domainId}", { params: { path: { shopId, domainId } } }),
    ),
  )
}
