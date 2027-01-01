import type { IdentityComponents } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call, type Result } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Device = IdentityComponents["schemas"]["ConnectedDevice"]
export type TwoStepStatus = IdentityComponents["schemas"]["StatusResponse"]

/** Réponse sans corps (204) : un succès, que `call` prendrait pour une panne. */
async function send(run: () => Promise<Result<unknown>>) {
  await call(async () => {
    const result = await withRefresh(run)
    return result.response.ok ? { ...result, data: true } : result
  })
}

export const codeOf = (error: unknown) =>
  error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : undefined

export const listDevices = () => call(() => withRefresh(() => api.identity.GET("/me/sessions")))

export const closeDevice = (sessionId: string) =>
  send(() => api.identity.DELETE("/me/sessions/{sessionId}", { params: { path: { sessionId } } }))

export const closeOtherDevices = () => send(() => api.identity.DELETE("/me/sessions"))

export const twoStepStatus = () => call(() => withRefresh(() => api.identity.GET("/auth/2fa")))

export const startSetup = () => call(() => withRefresh(() => api.identity.POST("/auth/2fa/setup")))

export const confirmSetup = (code: string) =>
  call(() => withRefresh(() => api.identity.POST("/auth/2fa/setup/confirm", { body: { code } })))

export const newRecoveryCodes = (code: string) =>
  call(() => withRefresh(() => api.identity.POST("/auth/2fa/recovery-codes", { body: { code } })))

export const disableTwoStep = (proof: { code: string } | { recoveryCode: string }) =>
  send(() => api.identity.POST("/auth/2fa/disable", { body: proof }))
