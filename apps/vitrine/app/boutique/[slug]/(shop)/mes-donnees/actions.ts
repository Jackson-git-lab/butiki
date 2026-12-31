"use server"

import { callApi, forgetSession, type Deletion, type Result } from "../../../../../lib/my-data"

export type Channel = "email" | "sms"
export type Proof = { code: string } | { recoveryCode: string }
export type Account = { mfaEnabled: boolean; deletion: Deletion | null }

// Une action serveur se laisse appeler avec n'importe quoi : seuls des textes courts partent vers l'API.
const text = (value: unknown) => (typeof value === "string" ? value.slice(0, 254) : "")
const signIn = (channel: Channel, address: string) =>
  channel === "sms"
    ? { path: "/auth/otp", body: { phone: text(address) } }
    : { path: "/auth/email", body: { email: text(address) } }

export async function sendCode(channel: Channel, address: string, locale: string): Promise<Result<unknown>> {
  const { path, body } = signIn(channel, address)
  return callApi(path, { method: "POST", body, locale: text(locale) })
}

/** Ouvre la session ; `factor` : la validation en deux étapes reste à saisir. */
export async function verifyCode(
  channel: Channel,
  address: string,
  code: string,
): Promise<Result<{ factor: boolean }>> {
  const { path, body } = signIn(channel, address)
  await forgetSession()
  const verified = await callApi(`${path}/verify`, { method: "POST", body: { ...body, code: text(code) } })
  if (!verified.ok) return verified
  const me = await callApi<{ mfaRequired?: boolean }>("/me")
  return me.ok ? { ok: true, data: { factor: !!me.data.mfaRequired } } : me
}

export async function verifyFactor(proof: Proof): Promise<Result<unknown>> {
  const body = "code" in proof ? { code: text(proof.code) } : { recoveryCode: text(proof.recoveryCode) }
  return callApi("/auth/2fa/verify", { method: "POST", body })
}

export async function loadAccount(): Promise<Result<Account>> {
  const me = await callApi<{ mfaEnabled?: boolean }>("/me")
  if (!me.ok) return me
  const deletion = await callApi<Deletion>("/me/deletion")
  return { ok: true, data: { mfaEnabled: !!me.data.mfaEnabled, deletion: deletion.ok ? deletion.data : null } }
}

/**
 * Chaque service rend sa part ; le fichier est assemblé ici, rien n'est gardé. S'il manque une part, pas de fichier.
 * La part du compte vient en premier, c'est elle qui prévient le titulaire.
 */
export async function exportData(): Promise<Result<{ exportedAt: string; json: string }>> {
  const account = await callApi<{ exportedAt: string }>("/me/export")
  if (!account.ok) return account
  const commerce = await callApi("/orders/mine/export")
  if (!commerce.ok) return commerce
  const payments = await callApi("/payments/mine/export")
  if (!payments.ok) return payments
  const { exportedAt } = account.data
  const file = { exportedAt, account: account.data, commerce: commerce.data, payments: payments.data }
  return { ok: true, data: { exportedAt, json: JSON.stringify(file, null, 2) } }
}

export async function requestDeletion(): Promise<Result<{ executeAt: string }>> {
  return callApi("/me/deletion", { method: "POST" })
}

export async function cancelDeletion(): Promise<Result<unknown>> {
  return callApi("/me/deletion", { method: "DELETE" })
}

export async function signOut(): Promise<void> {
  await callApi("/auth/logout", { method: "POST" })
  await forgetSession()
}
